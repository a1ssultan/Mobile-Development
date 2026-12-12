package kz.example.splitbill

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.data.CurrencyRateDao
import kz.example.splitbill.data.CurrencyRateEntity
import kz.example.splitbill.data.ProfileDto
import kz.example.splitbill.data.ProfileEntity
import kz.example.splitbill.data.ProfileRemoteDataSource
import kz.example.splitbill.data.ReminderSettingsEntity
import kz.example.splitbill.data.UserDao
import kz.example.splitbill.data.remote.CurrencyApi
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.AuthUser

// Test doubles for JVM unit tests. They exist only in the test source set.

/** Each call waits 1 s of virtual time (like a real request), then returns the next answer: a response, or an exception to throw. */
class FakeCurrencyApi(vararg answers: Any) : CurrencyApi {
    private val queue = ArrayDeque(answers.toList())
    var calls = 0
    var requestedBase: String? = null
    override suspend fun getLatestRates(base: String): ExchangeRatesResponse {
        calls++
        requestedBase = base
        delay(1_000)
        val next = queue.removeFirst()
        if (next is Exception) throw next
        return next as ExchangeRatesResponse
    }
}

class FakeCurrencyDao : CurrencyRateDao {
    val table = MutableStateFlow<List<CurrencyRateEntity>>(emptyList())
    override fun rates(): Flow<List<CurrencyRateEntity>> = table
    override suspend fun expiresAt(): Long? = table.value.minOfOrNull { it.expiresAt }
    override suspend fun clear() { table.value = emptyList() }
    override suspend fun insertAll(rates: List<CurrencyRateEntity>) = table.update { it + rates }
    override suspend fun replaceAll(rates: List<CurrencyRateEntity>) { table.value = rates }
}

class FakeUserDao : UserDao {
    val profiles = MutableStateFlow<Map<String, ProfileEntity>>(emptyMap())
    private val settings = MutableStateFlow<Map<String, ReminderSettingsEntity>>(emptyMap())
    override fun profile(uid: String): Flow<ProfileEntity?> = profiles.map { it[uid] }
    override suspend fun saveProfile(profile: ProfileEntity) = profiles.update { it + (profile.uid to profile) }
    override fun reminderSettings(uid: String): Flow<ReminderSettingsEntity?> = settings.map { it[uid] }
    override suspend fun saveReminderSettings(settings: ReminderSettingsEntity) = this.settings.update { it + (settings.ownerId to settings) }
}

/** [failure] is thrown by the next requests until it is cleared. */
class FakeAuthRepository(initial: AuthState = AuthState.Guest) : AuthRepository {
    private val state = MutableStateFlow(initial)
    override val authState: StateFlow<AuthState> = state
    var failure: Exception? = null
    val requests = mutableListOf<String>()

    override suspend fun signIn(email: String, password: String) = request("signIn $email", email, null)
    override suspend fun register(name: String, email: String, password: String) = request("register $name $email", email, name)
    override fun signOut() { state.value = AuthState.Guest }

    private suspend fun request(log: String, email: String, name: String?) {
        requests += log
        delay(1_000)
        failure?.let { throw it }
        state.value = AuthState.Authenticated(AuthUser("uid-$email", email, name, 1_000))
    }
}

class FakeProfileRemote : ProfileRemoteDataSource {
    val documents = mutableMapOf<String, ProfileDto>()
    var failure: Exception? = null
    override suspend fun load(uid: String): ProfileDto? { failure?.let { throw it }; return documents[uid] }
    override suspend fun createIfMissing(uid: String, profile: ProfileDto): ProfileDto {
        failure?.let { throw it }
        return documents.getOrPut(uid) { profile }
    }
    override suspend fun updateName(uid: String, name: String) {
        failure?.let { throw it }
        documents[uid] = documents.getValue(uid).copy(displayName = name)
    }
}
