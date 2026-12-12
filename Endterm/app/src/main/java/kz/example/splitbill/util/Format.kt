package kz.example.splitbill.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Text formatting shared by the UI, the share text and notifications.

val ru: Locale = Locale("ru", "RU")

fun tenge(value: Long): String = "${NumberFormat.getNumberInstance(ru).format(value)} ₸"

fun formatDate(millis: Long): String = SimpleDateFormat("d MMMM, HH:mm", ru).format(Date(millis))

/** With the year: used for dates that can be old (account creation, currency rates). */
fun formatFullDate(millis: Long): String = SimpleDateFormat("d MMMM yyyy, HH:mm", ru).format(Date(millis))

/** "45 704,00"; amounts below 1 keep 4 decimals, so small rates do not turn into 0,00. */
fun formatAmount(value: BigDecimal): String {
    val smallest = BigDecimal("0.0001")
    if (value.signum() > 0 && value < smallest) return "менее 0,0001"
    val decimals = if (value < BigDecimal.ONE && value.signum() > 0) 4 else 2
    return NumberFormat.getNumberInstance(ru).apply {
        minimumFractionDigits = decimals
        maximumFractionDigits = decimals
        roundingMode = RoundingMode.HALF_UP
    }.format(value)
}

/** Russian plural forms: plural(3, "долг", "долга", "долгов") = "долга". */
fun plural(n: Int, one: String, few: String, many: String): String = when {
    n % 100 in 11..14 -> many
    n % 10 == 1 -> one
    n % 10 in 2..4 -> few
    else -> many
}
