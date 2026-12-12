package kz.example.splitbill.model

import kz.example.splitbill.model.CurrencyConverter.Input
import kz.example.splitbill.util.formatAmount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CurrencyConverterTest {
    private val kzt = CurrencyRate(Currency.KZT, 1.0)
    private val usd = CurrencyRate(Currency("USD"), 500.0)
    private val eur = CurrencyRate(Currency("EUR"), 550.0)

    private fun convert(amount: String, from: CurrencyRate, to: CurrencyRate) = CurrencyConverter.convert(BigDecimal(amount), from, to)
    private fun assertAmount(expected: String, actual: BigDecimal) = assertEquals(0, BigDecimal(expected).compareTo(actual))

    @Test fun convertsThroughTenge() {
        assertAmount("20", convert("10000", kzt, usd))
        assertAmount("5000", convert("10", usd, kzt))
        assertAmount("1.1", convert("1", eur, usd))
        assertAmount("7.77", convert("7.77", usd, usd))
    }

    @Test fun acceptsDotAndComma() {
        assertEquals(Input.Valid(BigDecimal("12.5")), CurrencyConverter.parse(" 12,5 "))
        assertEquals(Input.Valid(BigDecimal("12.5")), CurrencyConverter.parse("12.5"))
        assertEquals(Input.Empty, CurrencyConverter.parse("  "))
    }

    @Test fun rejectsInvalidAmounts() {
        listOf("abc", "-5", "0", "0,00", "1.2.3", "1.234", "1e9", "99999999999").forEach {
            assertTrue(it, CurrencyConverter.parse(it) is Input.Invalid)
        }
    }

    @Test fun smallResultsAreNotShownAsZero() {
        assertEquals("0,0021", formatAmount(BigDecimal("0.00214")))
        assertEquals("менее 0,0001", formatAmount(BigDecimal("0.00003")))
        assertEquals("1 234,50", formatAmount(BigDecimal("1234.5")).replace(' ', ' '))
    }

    @Test fun currencyNameAndFlagComeFromThePlatform() {
        assertEquals("🇺🇸", Currency("USD").flag)
        assertEquals("💱", Currency("XAF").flag)
        assertEquals("KID", Currency("KID").name) // not an ISO code, but the API returns it
    }
}
