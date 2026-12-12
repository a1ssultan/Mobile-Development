package kz.example.splitbill

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kz.example.splitbill.data.AppDatabase
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.data.CurrencyRepository
import kz.example.splitbill.data.ProfileRemoteDataSource
import kz.example.splitbill.data.ProfileRepository
import kz.example.splitbill.data.ReminderSettingsRepository
import kz.example.splitbill.data.SplitBillRepository
import kz.example.splitbill.data.remote.CurrencyApi
import kz.example.splitbill.data.remote.RetrofitClient
import kz.example.splitbill.data.remote.firebase.FirebaseAuthRepository
import kz.example.splitbill.data.remote.firebase.FirestoreProfileDataSource
import kz.example.splitbill.notifications.DebtNotifier
import kz.example.splitbill.session.SessionManager
import kz.example.splitbill.work.AppWorkerFactory
import kz.example.splitbill.work.WorkScheduler

/**
 * Simple manual dependency injection: every object is created once, on first use, for the whole app.
 * The parts that talk to a server are `open`, so instrumented tests can replace them.
 */
open class AppContainer(private val context: Context) {
    protected open fun createDatabase(): AppDatabase = AppDatabase.create(context)
    private val database by lazy { createDatabase() }

    /** Null if the project was built without google-services.json. */
    private val firebaseApp: FirebaseApp? by lazy { FirebaseApp.getApps(context).firstOrNull() }

    // Remote data sources
    open val authRepository: AuthRepository by lazy { FirebaseAuthRepository(firebaseApp?.let { FirebaseAuth.getInstance(it) }) }
    protected open val profileRemote: ProfileRemoteDataSource by lazy { FirestoreProfileDataSource(firebaseApp?.let(::createFirestore)) }
    protected open val currencyApi: CurrencyApi by lazy { RetrofitClient.currencyApi }

    // Repositories
    val repository by lazy { SplitBillRepository(database.dao(), authRepository.authState) }
    val currencyRepository by lazy { CurrencyRepository(currencyApi, database.currencyDao()) }
    val profileRepository by lazy { ProfileRepository(profileRemote, database.userDao(), authRepository.authState) }
    val reminderSettings by lazy { ReminderSettingsRepository(database.userDao()) }

    // Background work and notifications
    val notifier by lazy { DebtNotifier(context) }
    val scheduler by lazy { WorkScheduler(context) }
    val sessionManager by lazy { SessionManager(authRepository, repository, profileRepository, reminderSettings, scheduler, notifier) }

    /** Room is our offline cache, so Firestore does not need its own copy of the profile on disk. */
    private fun createFirestore(app: FirebaseApp): FirebaseFirestore = FirebaseFirestore.getInstance(app).apply {
        firestoreSettings = FirebaseFirestoreSettings.Builder().setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
    }
}

open class SplitBillApp : Application(), Configuration.Provider {
    lateinit var container: AppContainer
        private set

    /** Lives as long as the app process; used for work that is not tied to a screen. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    protected open fun createContainer(): AppContainer = AppContainer(this)

    /** WorkManager is created on demand with our factory (its default initializer is removed in the manifest). */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(AppWorkerFactory { container }).build()

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        container.notifier.createChannel()
        container.scheduler.scheduleMaintenance()
        appScope.launch { container.sessionManager.run() }
    }
}
