package kz.example.splitbill.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.data.ReminderSettingsRepository
import kz.example.splitbill.data.SplitBillRepository
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.ReminderOutcome
import kz.example.splitbill.model.ReminderPolicy
import kz.example.splitbill.model.user
import kz.example.splitbill.notifications.DebtNotifications

/** Counts the unpaid debts of the signed-in user in Room and shows a notification if [ReminderPolicy] allows it. */
class DebtReminderWorker(
    context: Context,
    params: WorkerParameters,
    private val auth: AuthRepository,
    private val repository: SplitBillRepository,
    private val settings: ReminderSettingsRepository,
    private val notifier: DebtNotifications
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val outcome = remind()
        Result.success(workDataOf(KEY_OUTCOME to outcome.name))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("DebtReminderWorker", "Attempt $runAttemptCount failed", e)
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    private suspend fun remind(): ReminderOutcome {
        // The process may have just been started for this work: wait until the saved session is restored.
        val uid = auth.authState.first { it !is AuthState.Loading }.user?.uid ?: return ReminderOutcome.NOT_SIGNED_IN
        val summary = repository.debtSummary(uid)
        val current = settings.settings(uid).first()
        val now = repository.now()
        val outcome = ReminderPolicy.decide(
            summary, current.enabled, notifier.canNotify(), current.lastReminderAt, now, manual = inputData.getBoolean(KEY_MANUAL, false)
        )
        if (outcome == ReminderOutcome.SENT) {
            // The user could have signed out while the debts were being counted.
            if (auth.authState.value.user?.uid != uid) return ReminderOutcome.NOT_SIGNED_IN
            notifier.show(uid, summary)
            settings.reminderShown(uid, now)
        }
        return outcome
    }

    companion object {
        const val KEY_MANUAL = "manual"
        const val KEY_OUTCOME = "outcome"
    }
}
