package kz.example.splitbill.model

import java.math.BigDecimal
import java.math.MathContext

object CurrencyConverter {
    private val MAX_AMOUNT = BigDecimal("1000000000") // 1 billion
    private val format = Regex("""\d+([.,]\d{0,2})?""")

    sealed interface Input {
        data object Empty : Input
        data class Invalid(val message: String) : Input
        data class Valid(val amount: BigDecimal) : Input
    }

    /** Accepts "1500", "12.5" and "12,5". */
    fun parse(text: String): Input {
        val clean = text.trim()
        if (clean.isEmpty()) return Input.Empty
        if (!format.matches(clean)) return Input.Invalid("Введите число, не больше двух знаков после запятой")
        val amount = clean.replace(',', '.').toBigDecimal()
        return when {
            amount.signum() == 0 -> Input.Invalid("Сумма должна быть больше нуля")
            amount > MAX_AMOUNT -> Input.Invalid("Слишком большая сумма")
            else -> Input.Valid(amount)
        }
    }

    /** Every rate is stored in tenge, so any pair is converted through KZT: amount × from / to. */
    fun convert(amount: BigDecimal, from: CurrencyRate, to: CurrencyRate): BigDecimal =
        if (from.currency == to.currency) amount
        else amount.multiply(from.kztPerUnit.toBigDecimal()).divide(to.kztPerUnit.toBigDecimal(), MathContext.DECIMAL64)
}
