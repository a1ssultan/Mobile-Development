package kz.example.splitbill.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kz.example.splitbill.data.SplitBillRepository

/** Deletes bills that have been in the trash for more than 30 days. Works offline and does not need a session. */
class TrashCleanupWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: SplitBillRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        Result.success(workDataOf(KEY_DELETED to repository.purgeOldTrash()))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("TrashCleanupWorker", "Attempt $runAttemptCount failed", e)
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    companion object {
        const val KEY_DELETED = "deleted"
    }
}
