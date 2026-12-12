package kz.example.splitbill.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kz.example.splitbill.data.CurrencyRepository
import retrofit2.HttpException
import java.io.IOException

/**
 * Keeps the cached exchange rates fresh, so the converter has recent data even if the user opens it offline.
 * Runs only with a network connection (constraint). On failure the old cache stays untouched.
 */
class CurrencySyncWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: CurrencyRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        repository.refreshIfNeeded()
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("CurrencySyncWorker", "Attempt $runAttemptCount failed", e)
        // A temporary problem is worth another attempt (with exponential backoff); a broken answer is not.
        if (e.isTemporary() && runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    private fun Exception.isTemporary() = this is IOException || (this is HttpException && (code() >= 500 || code() == 429))
}
