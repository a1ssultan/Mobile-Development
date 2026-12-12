package kz.example.splitbill.model

import kz.example.splitbill.util.formatAmount
import kz.example.splitbill.util.ru

/** Names and flags come from the platform (ISO 4217), so every currency of the API is supported without a hardcoded table. */
data class Currency(val code: String) {
    val name: String
        get() = runCatching { java.util.Currency.getInstance(code).getDisplayName(ru) }
            .getOrDefault(code).replaceFirstChar { it.uppercase(ru) }

    /** The first two letters of a currency code are the country code (USD → US); codes starting with X belong to no country. */
    val flag: String
        get() = if (code.length < 2 || code.startsWith("X")) "💱"
        else code.take(2).map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

    companion object {
        val KZT = Currency("KZT")
    }
}

/** "1 [Currency.code] = [kztPerUnit] KZT", e.g. 1 USD = 467,29 KZT. */
data class CurrencyRate(val currency: Currency, val kztPerUnit: Double) {
    fun displayText(): String = "1 ${currency.code} = ${formatAmount(kztPerUnit.toBigDecimal())} KZT"
}

/**
 * Rates from the local cache.
 * [updatedAt] - when the provider published them, [fetchedAt] - when the app received them,
 * [expiresAt] - when the provider promises newer ones.
 */
data class CurrencyRates(val rates: List<CurrencyRate>, val updatedAt: Long?, val fetchedAt: Long, val expiresAt: Long) {
    fun isOutdated(now: Long): Boolean = now >= expiresAt
}
