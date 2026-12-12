package kz.example.splitbill.work

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import kz.example.splitbill.AppContainer

/** How many times a failed run is repeated before the worker waits for its next period. */
internal const val MAX_RETRIES = 3

/**
 * Gives workers their dependencies through the constructor, like AppViewModelProvider does for ViewModels.
 * The container is created in Application.onCreate(), so it exists even when Android starts the process
 * only to run a worker, without any Activity.
 */
class AppWorkerFactory(private val container: () -> AppContainer) : WorkerFactory() {
    override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? {
        val c = container()
        return when (workerClassName) {
            DebtReminderWorker::class.java.name ->
                DebtReminderWorker(appContext, workerParameters, c.authRepository, c.repository, c.reminderSettings, c.notifier)
            CurrencySyncWorker::class.java.name -> CurrencySyncWorker(appContext, workerParameters, c.currencyRepository)
            TrashCleanupWorker::class.java.name -> TrashCleanupWorker(appContext, workerParameters, c.repository)
            else -> null // WorkManager falls back to its default factory
        }
    }
}
