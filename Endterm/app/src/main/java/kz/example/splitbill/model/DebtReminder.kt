package kz.example.splitbill.model

import kz.example.splitbill.util.plural
import kz.example.splitbill.util.tenge

/** Unpaid debts in which the user takes part. Debts between two other friends are not counted. */
data class DebtSummary(val owedToMeCount: Int, val owedToMe: Long, val iOweCount: Int, val iOwe: Long) {
    val count: Int get() = owedToMeCount + iOweCount
    val total: Long get() = owedToMe + iOwe

    /** "3 невозвращённых долга на сумму 12 500 ₸" */
    fun shortText(): String =
        "$count ${plural(count, "невозвращённый долг", "невозвращённых долга", "невозвращённых долгов")} на сумму ${tenge(total)}"

    fun details(): String = listOfNotNull(
        "Вам должны ${tenge(owedToMe)} ($owedToMeCount)".takeIf { owedToMeCount > 0 },
        "Вы должны ${tenge(iOwe)} ($iOweCount)".takeIf { iOweCount > 0 }
    ).joinToString("\n")

    companion object {
        fun of(bills: List<Bill>): DebtSummary {
            val open = bills.filter { it.deletedAt == null }.flatMap { it.debts }.filterNot { it.paid }
            val toMe = open.filter { it.to.isMe }
            val mine = open.filter { it.from.isMe }
            return DebtSummary(toMe.size, toMe.sumOf { it.amount }, mine.size, mine.sumOf { it.amount })
        }
    }
}

/** What happened when the app checked whether a reminder is needed. */
enum class ReminderOutcome { SENT, NO_DEBTS, DISABLED, NO_PERMISSION, TOO_EARLY, NOT_SIGNED_IN }

object ReminderPolicy {
    /** Slightly less than a day, because WorkManager does not run periodic work at an exact time. */
    const val MIN_INTERVAL = 20 * 60 * 60 * 1000L

    /** [manual] = the user tapped "check now", so the "once a day" limit does not apply. */
    fun decide(summary: DebtSummary, enabled: Boolean, canNotify: Boolean, lastReminderAt: Long?, now: Long, manual: Boolean): ReminderOutcome = when {
        !enabled -> ReminderOutcome.DISABLED
        summary.count == 0 -> ReminderOutcome.NO_DEBTS
        !canNotify -> ReminderOutcome.NO_PERMISSION
        !manual && lastReminderAt != null && now - lastReminderAt < MIN_INTERVAL -> ReminderOutcome.TOO_EARLY
        else -> ReminderOutcome.SENT
    }
}
