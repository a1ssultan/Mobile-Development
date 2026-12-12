package kz.example.splitbill

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.runner.AndroidJUnitRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kz.example.splitbill.data.AppDatabase
import kz.example.splitbill.data.AuthException
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.data.ProfileDto
import kz.example.splitbill.data.ProfileException
import kz.example.splitbill.data.ProfileRemoteDataSource
import kz.example.splitbill.data.remote.CurrencyApi
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.AuthUser
import java.io.IOException

// Instrumented tests run the real app (screens, navigation, Room, WorkManager, notifications);
// only the servers are replaced. Nothing from this file gets into the APK of the app.

class TestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader, className: String, context: Context): Application =
        super.newApplication(cl, TestSplitBillApp::class.java.name, context)
}

class TestSplitBillApp : SplitBillApp() {
    override fun createContainer(): AppContainer = TestContainer(this)
}

class TestContainer(private val context: Context) : AppContainer(context) {
    lateinit var testDatabase: AppDatabase
    val server = FakeServer()
    override fun createDatabase(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build().also { testDatabase = it }
    override val authRepository: AuthRepository get() = server.auth
    override val profileRemote: ProfileRemoteDataSource get() = server.profiles
    override val currencyApi: CurrencyApi get() = server.currencies
}

/** In-memory replacement of Firebase and of the exchange rate API. [online] = false makes every request fail. */
class FakeServer {
    var online = true
    private class Account(val user: AuthUser, val password: String)
    private val accounts = mutableMapOf<String, Account>()

    val auth = object : AuthRepository {
        private val state = MutableStateFlow<AuthState>(AuthState.Guest)
        override val authState: StateFlow<AuthState> = state
        override suspend fun signIn(email: String, password: String) {
            if (!online) throw AuthException("Нет подключения к интернету. Проверьте сеть и попробуйте ещё раз.")
            val account = accounts[email]?.takeIf { it.password == password } ?: throw AuthException("Неверный email или пароль")
            state.value = AuthState.Authenticated(account.user)
        }
        override suspend fun register(name: String, email: String, password: String) {
            if (email in accounts) throw AuthException("Аккаунт с таким email уже есть. Войдите в него.")
            accounts[email] = Account(AuthUser("uid-of-$email", email, name, System.currentTimeMillis()), password)
            signIn(email, password)
        }
        override fun signOut() { state.value = AuthState.Guest }
    }

    val profiles = object : ProfileRemoteDataSource {
        private val documents = mutableMapOf<String, ProfileDto>()
        private fun check() { if (!online) throw ProfileException("Нет подключения к серверу. Проверьте интернет.") }
        override suspend fun load(uid: String): ProfileDto? { check(); return documents[uid] }
        override suspend fun createIfMissing(uid: String, profile: ProfileDto): ProfileDto { check(); return documents.getOrPut(uid) { profile } }
        override suspend fun updateName(uid: String, name: String) { check(); documents[uid] = documents.getValue(uid).copy(displayName = name) }
    }

    val currencies = object : CurrencyApi {
        override suspend fun getLatestRates(base: String): ExchangeRatesResponse {
            if (!online) throw IOException("offline")
            return ExchangeRatesResponse("success", "KZT", rates = mapOf("USD" to 0.002, "EUR" to 0.0018, "RUB" to 0.18))
        }
    }
}
