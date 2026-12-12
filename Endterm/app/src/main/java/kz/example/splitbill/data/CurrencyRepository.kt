package kz.example.splitbill.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kz.example.splitbill.data.remote.CurrencyApi
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import kz.example.splitbill.model.Currency
import kz.example.splitbill.model.CurrencyRate
import kz.example.splitbill.model.CurrencyRates

/** Thrown when the server answers, but with "result": "error" or without the rates we need. */
class CurrencyApiException(message: String) : Exception(message)

/**
 * Offline-first exchange rates. Room is the single source of truth:
 * REST API → Retrofit → this repository → Room → Flow → ViewModel → UI.
 * The UI only reads [rates]; a refresh writes to Room, and Room notifies the UI.
 */
class CurrencyRepository(
    private val api: CurrencyApi,
    private val dao: CurrencyRateDao,
    private val clock: () -> Long = System::currentTimeMillis
) {
    /** The screen and CurrencySyncWorker may ask at the same moment: requests wait for each other instead of running twice. */
    private val mutex = Mutex()

    /** Cached rates, or null if nothing has been downloaded yet. */
    val rates: Flow<CurrencyRates?> = dao.rates().map(::toCurrencyRates)

    fun now(): Long = clock()

    /**
     * Always asks the server (the Refresh and Retry buttons). Network errors are thrown to the caller.
     * The cache is replaced only after a valid answer, so a failed request never deletes the old rates.
     */
    suspend fun refresh() = mutex.withLock { download() }

    /** Asks the server only if the cache is empty or the provider has newer rates. Returns false if no request was needed. */
    suspend fun refreshIfNeeded(): Boolean = mutex.withLock {
        val expiresAt = dao.expiresAt()
        if (expiresAt != null && clock() < expiresAt) return@withLock false
        download()
        true
    }

    private suspend fun download() = dao.replaceAll(toEntities(api.getLatestRates(Currency.KZT.code), clock()))

    companion object {
        /** The provider updates rates once a day. If it is late, the app asks again in an hour, not on every visit. */
        private const val MIN_LIFETIME = 60 * 60 * 1000L
        private const val DEFAULT_LIFETIME = 24 * 60 * 60 * 1000L

        /** Shown first, in this order; all other currencies follow alphabetically. */
        val POPULAR_CURRENCIES = listOf("USD", "EUR", "GBP", "RUB", "CNY", "TRY", "AED", "JPY", "KRW", "CHF")

        /**
         * Validation and mapping DTO → entities.
         * The API gives "1 KZT = 0.00214 USD"; people expect "1 USD = 467,29 KZT", so we take 1 / rate.
         * Broken values (zero, negative, not finite) are skipped.
         */
        fun toEntities(response: ExchangeRatesResponse, now: Long): List<CurrencyRateEntity> {
            if (response.result != "success") {
                throw CurrencyApiException("Сервер вернул ошибку: ${response.errorType ?: "неизвестно"}")
            }
            if (response.baseCode != null && response.baseCode != Currency.KZT.code) {
                throw CurrencyApiException("Сервер вернул курсы для другой валюты.")
            }
            val expiresAt = maxOf(response.nextUpdateUnix?.let { it * 1000 } ?: (now + DEFAULT_LIFETIME), now + MIN_LIFETIME)
            val rates = response.rates
                .filter { (code, perKzt) -> code != Currency.KZT.code && perKzt.isFinite() && perKzt > 0.0 }
                .map { (code, perKzt) -> CurrencyRateEntity(code, 1.0 / perKzt, response.lastUpdateUnix?.let { it * 1000 }, now, expiresAt) }
            if (rates.isEmpty()) throw CurrencyApiException("Сервер не вернул курсы валют.")
            return rates
        }

        /** Mapping entities → domain model. */
        fun toCurrencyRates(rows: List<CurrencyRateEntity>): CurrencyRates? {
            val first = rows.firstOrNull() ?: return null
            val sorted = rows.sortedWith(
                compareBy({ POPULAR_CURRENCIES.indexOf(it.code).let { i -> if (i == -1) Int.MAX_VALUE else i } }, { it.code })
            )
            return CurrencyRates(sorted.map { CurrencyRate(Currency(it.code), it.kztPerUnit) }, first.updatedAt, first.fetchedAt, first.expiresAt)
        }
    }
}
