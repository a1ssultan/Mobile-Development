package kz.example.splitbill.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.first
import kz.example.splitbill.model.ReminderOutcome
import java.util.Calendar
import java.util.concurrent.TimeUnit

interface ReminderScheduler {
    fun scheduleDebtReminders()
    fun cancelDebtReminders()
    /** Runs the same worker right now and returns what it did; null if the work failed. */
    suspend fun checkDebtsNow(): ReminderOutcome?
}

/** All WorkManager requests of the app. Unique names guarantee that restarting the app never creates a second copy. */
class WorkScheduler(private val context: Context) : ReminderScheduler {
    private val workManager get() = WorkManager.getInstance(context)

    /** Work that does not depend on the account. Called on every app start; KEEP leaves an existing schedule as it is. */
    fun scheduleMaintenance() {
        workManager.enqueueUniquePeriodicWork(
            CURRENCY_SYNC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<CurrencySyncWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
        )
        workManager.enqueueUniquePeriodicWork(
            TRASH_CLEANUP, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<TrashCleanupWorker>(1, TimeUnit.DAYS).build()
        )
    }

    /** Once a day, approximately in the evening: Android decides the exact moment and may postpone it to save battery. */
    override fun scheduleDebtReminders() {
        workManager.enqueueUniquePeriodicWork(
            DEBT_REMINDER, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DebtReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(millisUntilEvening(Calendar.getInstance()), TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
        )
    }

    override fun cancelDebtReminders() {
        workManager.cancelUniqueWork(DEBT_REMINDER)
        workManager.cancelUniqueWork(DEBT_CHECK_NOW)
    }

    override suspend fun checkDebtsNow(): ReminderOutcome? {
        val request = OneTimeWorkRequestBuilder<DebtReminderWorker>()
            .setInputData(workDataOf(DebtReminderWorker.KEY_MANUAL to true))
            .build()
        workManager.enqueueUniqueWork(DEBT_CHECK_NOW, ExistingWorkPolicy.REPLACE, request)
        val result = workManager.getWorkInfoByIdFlow(request.id).first { it == null || it.state.isFinished }
        return result?.outputData?.getString(DebtReminderWorker.KEY_OUTCOME)?.let(ReminderOutcome::valueOf)
    }

    companion object {
        const val CURRENCY_SYNC = "currency_sync"
        const val TRASH_CLEANUP = "trash_cleanup"
        const val DEBT_REMINDER = "debt_reminder"
        const val DEBT_CHECK_NOW = "debt_check_now"
        private const val EVENING_HOUR = 19

        fun millisUntilEvening(now: Calendar): Long {
            val evening = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, EVENING_HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_MONTH, 1)
            }
            return evening.timeInMillis - now.timeInMillis
        }
    }
}
