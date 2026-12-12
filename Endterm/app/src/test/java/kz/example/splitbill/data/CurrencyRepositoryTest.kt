package kz.example.splitbill.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kz.example.splitbill.FakeCurrencyApi
import kz.example.splitbill.FakeCurrencyDao
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CurrencyRepositoryTest {

    /** A shortened copy of a real response from https://open.er-api.com/v6/latest/KZT */
    private val sampleJson = """
        {"result":"success","provider":"https://www.exchangerate-api.com",
         "time_last_update_unix":1796083351,"time_last_update_utc":"Tue, 01 Dec 2026 00:02:31 +0000",
         "time_next_update_unix":1796171021,
         "base_code":"KZT",
         "rates":{"KZT":1,"USD":0.002,"EUR":0.0025,"KRW":2.5,"AMD":0.78}}
    """.trimIndent()

    private val json = Json { ignoreUnknownKeys = true }
    private val response = json.decodeFromString<ExchangeRatesResponse>(sampleJson)
    private var now = 1796090000000L
    private val dao = FakeCurrencyDao()
    private fun repository(api: FakeCurrencyApi) = CurrencyRepository(api, dao) { now }

    @Test fun dtoParsesRealResponseShape() {
        assertEquals("success", response.result)
        assertEquals("KZT", response.baseCode)
        assertEquals(1796083351L, response.lastUpdateUnix)
        assertEquals(1796171021L, response.nextUpdateUnix)
        assertEquals(0.002, response.rates.getValue("USD"), 0.0)
    }

    @Test fun ratesAreInvertedToKztPerUnitAndPopularGoFirst() = runTest {
        val api = FakeCurrencyApi(response)
        val repository = repository(api)
        repository.refresh()
        val result = repository.rates.first()!!

        assertEquals("KZT", api.requestedBase)
        // KZT itself is not stored; AMD is not popular, so it goes after the popular ones.
        assertEquals(listOf("USD", "EUR", "KRW", "AMD"), result.rates.map { it.currency.code })
        assertEquals(500.0, result.rates[0].kztPerUnit, 1e-9) // 1 / 0.002
        assertEquals(400.0, result.rates[1].kztPerUnit, 1e-9) // 1 / 0.0025
        assertEquals(1796083351000L, result.updatedAt)
        assertEquals(now, result.fetchedAt)
        assertEquals(1796171021000L, result.expiresAt)
        assertEquals("1 USD = 500,00 KZT", result.rates[0].displayText())
        assertEquals("1 KRW = 0,4000 KZT", result.rates[2].displayText())
    }

    @Test fun nothingIsEmittedBeforeTheFirstDownload() = runTest {
        assertNull(repository(FakeCurrencyApi()).rates.first())
    }

    @Test fun freshCacheNeedsNoRequestAndExpiredCacheDoes() = runTest {
        val api = FakeCurrencyApi(response, response)
        val repository = repository(api)
        assertTrue(repository.refreshIfNeeded()) // empty cache
        assertFalse(repository.refreshIfNeeded())
        assertEquals(1, api.calls)

        now = 1796171021000L // the provider has published newer rates
        assertTrue(repository.rates.first()!!.isOutdated(now))
        assertTrue(repository.refreshIfNeeded())
        assertEquals(2, api.calls)
        // The provider has not moved its "next update" time: we still wait at least an hour.
        assertFalse(repository.refreshIfNeeded())
    }

    @Test fun simultaneousRequestsAreMerged() = runTest {
        val api = FakeCurrencyApi(response)
        val repository = repository(api)
        val results = listOf(async { repository.refreshIfNeeded() }, async { repository.refreshIfNeeded() }).awaitAll()
        assertEquals(listOf(true, false), results)
        assertEquals(1, api.calls)
    }

    @Test fun failedRefreshKeepsCachedRates() = runTest {
        val broken = ExchangeRatesResponse(result = "success", rates = mapOf("KZT" to 1.0))
        val repository = repository(FakeCurrencyApi(response, IOException("offline"), broken))
        repository.refresh()
        val cached = repository.rates.first()
        assertTrue(runCatching { repository.refresh() }.exceptionOrNull() is IOException)
        assertEquals(cached, repository.rates.first())
        assertTrue(runCatching { repository.refresh() }.exceptionOrNull() is CurrencyApiException)
        assertEquals(cached, repository.rates.first())
    }

    @Test fun errorResultThrowsCurrencyApiException() {
        val error = ExchangeRatesResponse(result = "error", errorType = "unsupported-code")
        val e = assertThrows(CurrencyApiException::class.java) { CurrencyRepository.toEntities(error, now) }
        assertEquals("Сервер вернул ошибку: unsupported-code", e.message)
    }

    @Test fun emptyOrBrokenRatesAreRejected() {
        fun rates(vararg rates: Pair<String, Double>) = ExchangeRatesResponse(result = "success", rates = mapOf(*rates))
        assertThrows(CurrencyApiException::class.java) { CurrencyRepository.toEntities(rates("KZT" to 1.0), now) }
        assertThrows(CurrencyApiException::class.java) { CurrencyRepository.toEntities(rates("USD" to 0.0, "EUR" to -1.0, "GBP" to Double.NaN), now) }
        assertThrows(CurrencyApiException::class.java) { CurrencyRepository.toEntities(rates("USD" to 1.0).copy(baseCode = "EUR"), now) }
    }
}
