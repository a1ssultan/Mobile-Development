package kz.example.splitbill.data

import kz.example.splitbill.data.remote.CurrencyApi
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import kz.example.splitbill.model.Currency
import kz.example.splitbill.model.CurrencyRate
import kz.example.splitbill.model.CurrencyRates

/** Thrown when the server answers, but with "result": "error" or without the rates we need. */
class CurrencyApiException(message: String) : Exception(message)

/**
 * Loads exchange rates from the REST API and turns the DTO into domain models for the UI.
 * The ViewModel never sees Retrofit or JSON classes, only [CurrencyRates].
 */
class CurrencyRepository(private val api: CurrencyApi) {

    /** Network errors (no internet, HTTP errors) are thrown as exceptions; the ViewModel turns them into an Error state. */
    suspend fun getRates(): CurrencyRates = toCurrencyRates(api.getLatestRates(BASE_CURRENCY))

    companion object {
        const val BASE_CURRENCY = "KZT"

        /** The currencies shown on the screen, in this order. */
        val POPULAR_CURRENCIES = listOf(
            Currency("USD", "US Dollar", "🇺🇸"),
            Currency("EUR", "Euro", "🇪🇺"),
            Currency("GBP", "British Pound", "🇬🇧"),
            Currency("RUB", "Russian Ruble", "🇷🇺"),
            Currency("CNY", "Chinese Yuan", "🇨🇳"),
            Currency("TRY", "Turkish Lira", "🇹🇷"),
            Currency("AED", "UAE Dirham", "🇦🇪"),
            Currency("JPY", "Japanese Yen", "🇯🇵"),
            Currency("KRW", "South Korean Won", "🇰🇷"),
            Currency("CHF", "Swiss Franc", "🇨🇭")
        )

        /**
         * Mapping DTO → domain model.
         * The API gives "1 KZT = 0.002188 USD"; people expect "1 USD = 457.04 KZT", so we take 1 / rate.
         * Currencies missing from the response are skipped.
         */
        fun toCurrencyRates(response: ExchangeRatesResponse): CurrencyRates {
            if (response.result != "success") {
                throw CurrencyApiException("The server returned an error: ${response.errorType ?: "unknown"}")
            }
            val rates = POPULAR_CURRENCIES.mapNotNull { currency ->
                val perKzt = response.rates[currency.code]
                if (perKzt == null || perKzt <= 0.0) null else CurrencyRate(currency, kztPerUnit = 1.0 / perKzt)
            }
            if (rates.isEmpty()) throw CurrencyApiException("The server returned no exchange rates.")
            return CurrencyRates(rates, updatedAtMillis = response.lastUpdateUnix?.let { it * 1000 })
        }
    }
}
