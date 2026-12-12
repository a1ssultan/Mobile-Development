package kz.example.splitbill

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kz.example.splitbill.data.AppDatabase
import kz.example.splitbill.data.CurrencyRepository
import kz.example.splitbill.data.ReminderSettingsRepository
import kz.example.splitbill.data.SplitBillRepository
import kz.example.splitbill.data.remote.CurrencyApi
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import kz.example.splitbill.model.DebtSummary
import kz.example.splitbill.model.ReminderOutcome
import kz.example.splitbill.model.user
import kz.example.splitbill.notifications.DebtNotifications
import kz.example.splitbill.work.CurrencySyncWorker
import kz.example.splitbill.work.DebtReminderWorker
import kz.example.splitbill.work.TrashCleanupWorker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class WorkersTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val server = FakeServer()
    private val repository = SplitBillRepository(db.dao(), server.auth.authState)
    private val settings = ReminderSettingsRepository(db.userDao())

    private val notifier = object : DebtNotifications {
        var allowed = true
        val shown = mutableListOf<Pair<String, DebtSummary>>()
        override fun canNotify() = allowed
        override fun show(uid: String, summary: DebtSummary) { shown += uid to summary }
        override fun cancel() = Unit
    }

    @After fun close() = db.close()

    private inline fun <reified W : CoroutineWorker> run(attempt: Int = 0, manual: Boolean = false, crossinline create: (Context, WorkerParameters) -> W): Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                create(appContext, workerParameters)
        }
        val worker = TestListenableWorkerBuilder<W>(context)
            .setWorkerFactory(factory)
            .setRunAttemptCount(attempt)
            .setInputData(workDataOf(DebtReminderWorker.KEY_MANUAL to manual))
            .build()
        return runBlocking { worker.doWork() }
    }

    private fun remind(manual: Boolean = false): ReminderOutcome {
        val result = run(manual = manual) { c, p -> DebtReminderWorker(c, p, server.auth, repository, settings, notifier) }
        return ReminderOutcome.valueOf(result.outputData.getString(DebtReminderWorker.KEY_OUTCOME)!!)
    }

    private suspend fun registerWithDebt(name: String, amount: Long): String {
        server.auth.register(name, "$name@mail.kz", "secret123")
        val uid = server.auth.authState.value.user!!.uid
        repository.saveSelf(uid, name)
        val me = repository.friends.first().single().id
        val friend = repository.addFriend("Friend")
        val bill = repository.saveBill(null, "Bill", "", 0, me, listOf(me, friend))
        repository.saveItem(bill, null, "Item", amount, 1, setOf(friend))
        return uid
    }

    @Test fun reminderUsesRealDebtsOfTheCurrentAccountOnly() = runBlocking {
        assertEquals(ReminderOutcome.NOT_SIGNED_IN, remind())
        val a = registerWithDebt("a", 5000)
        assertEquals(ReminderOutcome.SENT, remind())
        assertEquals(listOf(a to DebtSummary(1, 5000, 0, 0)), notifier.shown)

        server.auth.signOut()
        assertEquals(ReminderOutcome.NOT_SIGNED_IN, remind(manual = true))
        val b = registerWithDebt("b", 700)
        assertEquals(ReminderOutcome.SENT, remind())
        assertEquals(b to DebtSummary(1, 700, 0, 0), notifier.shown.last())
        assertEquals(2, notifier.shown.size)
    }

    @Test fun reminderRespectsPermissionSettingsAndDailyLimit() = runBlocking {
        val uid = registerWithDebt("a", 5000)
        notifier.allowed = false
        assertEquals(ReminderOutcome.NO_PERMISSION, remind())
        assertNull(settings.settings(uid).first().lastReminderAt)

        notifier.allowed = true
        assertEquals(ReminderOutcome.SENT, remind())
        assertEquals(ReminderOutcome.TOO_EARLY, remind())
        assertEquals(ReminderOutcome.SENT, remind(manual = true))

        settings.setEnabled(uid, false)
        assertEquals(ReminderOutcome.DISABLED, remind(manual = true))
        assertEquals(2, notifier.shown.size)
    }

    @Test fun currencySyncUpdatesCacheRetriesAndKeepsOldRates() = runBlocking {
        var now = 0L
        val rates = CurrencyRepository(server.currencies, db.currencyDao()) { now }
        assertEquals(Result.success(), run { c, p -> CurrencySyncWorker(c, p, rates) })
        val cached = rates.rates.first()
        assertEquals(3, cached?.rates?.size)

        now += 25 * 60 * 60 * 1000L // the cache has expired
        server.online = false
        assertEquals(Result.retry(), run { c, p -> CurrencySyncWorker(c, p, rates) })
        assertEquals(Result.failure(), run(attempt = 3) { c, p -> CurrencySyncWorker(c, p, rates) })
        assertEquals(cached, rates.rates.first())

        // A broken answer will not get better after a minute, so there is no retry.
        val broken = CurrencyRepository(object : CurrencyApi {
            override suspend fun getLatestRates(base: String) = ExchangeRatesResponse("error", errorType = "quota-reached")
        }, db.currencyDao()) { now }
        assertEquals(Result.failure(), run { c, p -> CurrencySyncWorker(c, p, broken) })
        assertEquals(cached, broken.rates.first())
    }

    @Test fun databaseErrorIsRetriedAndThenFails() = runBlocking {
        registerWithDebt("a", 5000)
        val brokenRepository = SplitBillRepository(db.dao(), server.auth.authState) { throw IOException("clock") }
        val cleanup = { attempt: Int -> run(attempt) { c, p -> TrashCleanupWorker(c, p, brokenRepository) } }
        assertEquals(Result.retry(), cleanup(0))
        assertEquals(Result.failure(), cleanup(3))
    }

    @Test fun trashCleanupReportsHowManyBillsWereDeleted() = runBlocking {
        registerWithDebt("a", 5000)
        val bill = repository.bills.first().single()
        db.dao().setDeletedAt(bill.id, server.auth.authState.value.user!!.uid, 1) // 1970
        val result = run { c, p -> TrashCleanupWorker(c, p, repository) }
        assertEquals(Result.success(workDataOf(TrashCleanupWorker.KEY_DELETED to 1)), result)
        assertEquals(0, repository.trash.first().size)
    }
}
