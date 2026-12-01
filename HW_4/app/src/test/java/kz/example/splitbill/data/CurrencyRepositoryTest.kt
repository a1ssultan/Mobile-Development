package kz.example.splitbill.data

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kz.example.splitbill.data.remote.CurrencyApi
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CurrencyRepositoryTest {

    /** A shortened copy of a real response from https://open.er-api.com/v6/latest/KZT */
    private val sampleJson = """
        {"result":"success","provider":"https://www.exchangerate-api.com",
         "time_last_update_unix":1796083351,"time_last_update_utc":"Tue, 01 Dec 2026 00:02:31 +0000",
         "base_code":"KZT",
         "rates":{"KZT":1,"USD":0.002,"EUR":0.0025,"KRW":2.5,"AMD":0.78}}
    """.trimIndent()

    private val json = Json { ignoreUnknownKeys = true }

    private class FakeApi(private val response: ExchangeRatesResponse) : CurrencyApi {
        var requestedBase: String? = null
        override suspend fun getLatestRates(base: String): ExchangeRatesResponse {
            requestedBase = base
            return response
        }
    }

    @Test fun dtoParsesRealResponseShape() {
        val dto = json.decodeFromString<ExchangeRatesResponse>(sampleJson)
        assertEquals("success", dto.result)
        assertEquals("KZT", dto.baseCode)
        assertEquals(1796083351L, dto.lastUpdateUnix)
        assertEquals(0.002, dto.rates.getValue("USD"), 0.0)
    }

    @Test fun ratesAreInvertedToKztPerUnitAndKeepPopularOrder() = runTest {
        val api = FakeApi(json.decodeFromString(sampleJson))
        val result = CurrencyRepository(api).getRates()

        assertEquals("KZT", api.requestedBase)
        // AMD is not a "popular" currency; GBP etc. are missing in the sample, so they are skipped.
        assertEquals(listOf("USD", "EUR", "KRW"), result.rates.map { it.currency.code })
        assertEquals(500.0, result.rates[0].kztPerUnit, 1e-9) // 1 / 0.002
        assertEquals(400.0, result.rates[1].kztPerUnit, 1e-9) // 1 / 0.0025
        assertEquals(1796083351000L, result.updatedAtMillis)
    }

    @Test fun displayTextIsHumanReadable() {
        val rates = CurrencyRepository.toCurrencyRates(json.decodeFromString(sampleJson)).rates
        assertEquals("1 USD = 500.00 KZT", rates[0].displayText())
        assertEquals("1 KRW = 0.4000 KZT", rates[2].displayText())
    }

    @Test fun errorResultThrowsCurrencyApiException() {
        val error = ExchangeRatesResponse(result = "error", errorType = "unsupported-code")
        val e = assertThrows(CurrencyApiException::class.java) { CurrencyRepository.toCurrencyRates(error) }
        assertEquals("The server returned an error: unsupported-code", e.message)
    }

    @Test fun emptyRatesThrowCurrencyApiException() {
        assertThrows(CurrencyApiException::class.java) {
            CurrencyRepository.toCurrencyRates(ExchangeRatesResponse(result = "success", rates = mapOf("KZT" to 1.0)))
        }
    }
}
