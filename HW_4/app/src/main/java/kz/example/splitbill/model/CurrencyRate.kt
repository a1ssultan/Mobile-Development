package kz.example.splitbill.model

import java.util.Locale

/** A currency shown on the Currency Rates screen. */
data class Currency(val code: String, val name: String, val flag: String)

/** "1 [Currency.code] = [kztPerUnit] KZT", e.g. 1 USD = 457.04 KZT. */
data class CurrencyRate(val currency: Currency, val kztPerUnit: Double) {

    /** Text for the screen: "1 USD = 457.04 KZT". Rates below 1 KZT (e.g. KRW) get 4 decimals: "1 KRW = 0.3441 KZT". */
    fun displayText(): String {
        val decimals = if (kztPerUnit < 1.0) 4 else 2
        return "1 ${currency.code} = ${String.format(Locale.US, "%,.${decimals}f", kztPerUnit)} KZT"
    }
}

/** The result of one successful request: the rates plus when the API last updated them. */
data class CurrencyRates(val rates: List<CurrencyRate>, val updatedAtMillis: Long?)
