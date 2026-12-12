package kz.example.splitbill.model

import kz.example.splitbill.util.plural
import org.junit.Assert.assertEquals
import org.junit.Test

class DebtReminderTest {
    private val me = Friend(1, "Me", isMe = true)
    private val ali = Friend(2, "Ali")
    private val dana = Friend(3, "Dana")

    private fun bill(payer: Friend, people: List<Friend>, price: Long, paidBack: Set<Long> = emptySet(), deletedAt: Long? = null) =
        Bill(1, "Bill", "", 0, 0, payer, people, listOf(BillItem(1, "Item", price, 1)), paidBack, deletedAt)

    @Test fun countsOnlyMyUnpaidDebtsOfActiveBills() {
        val summary = DebtSummary.of(
            listOf(
                bill(me, listOf(me, ali, dana), 15000, paidBack = setOf(3)), // Ali owes me 5000
                bill(ali, listOf(me, ali), 8000),                            // I owe Ali 4000
                bill(ali, listOf(ali, dana), 10000),                         // not my debt
                bill(me, listOf(me, ali), 6000, deletedAt = 1)               // in the trash
            )
        )
        assertEquals(DebtSummary(owedToMeCount = 1, owedToMe = 5000, iOweCount = 1, iOwe = 4000), summary)
        assertEquals("2 невозвращённых долга на сумму 9 000 ₸", summary.shortText().replace(' ', ' '))
    }

    private val some = DebtSummary(1, 5000, 0, 0)
    private val none = DebtSummary(0, 0, 0, 0)
    private fun decide(
        summary: DebtSummary = some, enabled: Boolean = true, canNotify: Boolean = true, last: Long? = null, manual: Boolean = false
    ) = ReminderPolicy.decide(summary, enabled, canNotify, last, now = ReminderPolicy.MIN_INTERVAL * 10, manual)

    @Test fun reminderIsSentOnlyWhenItMakesSense() {
        assertEquals(ReminderOutcome.SENT, decide())
        assertEquals(ReminderOutcome.NO_DEBTS, decide(summary = none))
        assertEquals(ReminderOutcome.DISABLED, decide(enabled = false))
        assertEquals(ReminderOutcome.NO_PERMISSION, decide(canNotify = false))
    }

    @Test fun notMoreThanOnceADayUnlessAskedByTheUser() {
        val recently = ReminderPolicy.MIN_INTERVAL * 10 - 1000
        assertEquals(ReminderOutcome.TOO_EARLY, decide(last = recently))
        assertEquals(ReminderOutcome.SENT, decide(last = recently, manual = true))
        assertEquals(ReminderOutcome.SENT, decide(last = ReminderPolicy.MIN_INTERVAL * 9))
    }

    @Test fun russianPlurals() {
        fun form(n: Int) = plural(n, "долг", "долга", "долгов")
        assertEquals(listOf("долг", "долга", "долгов", "долгов", "долг", "долгов"), listOf(1, 3, 5, 11, 21, 112).map(::form))
    }
}
