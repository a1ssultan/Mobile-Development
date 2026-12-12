package kz.example.splitbill.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.AuthUser
import kz.example.splitbill.model.UserProfile
import kz.example.splitbill.model.user

/** The remote document users/{uid} as it is stored in Cloud Firestore. */
data class ProfileDto(val displayName: String, val email: String, val createdAt: Long?)

/** Implemented by FirestoreProfileDataSource. All functions throw [ProfileException]. */
interface ProfileRemoteDataSource {
    /** Null if the document does not exist. */
    suspend fun load(uid: String): ProfileDto?
    /** Creates the document if it does not exist yet, and returns what is stored after that. */
    suspend fun createIfMissing(uid: String, profile: ProfileDto): ProfileDto
    suspend fun updateName(uid: String, name: String)
}

class ProfileException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Firestore → Room → UI. The last received profile stays available offline. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileRepository(
    private val remote: ProfileRemoteDataSource,
    private val dao: UserDao,
    private val authState: StateFlow<AuthState>,
    private val clock: () -> Long = System::currentTimeMillis
) {
    /** Cached profile of the current user; null for a guest or before the first successful download. */
    val profile: Flow<UserProfile?> = authState.map { it.user?.uid }.distinctUntilChanged().flatMapLatest { uid ->
        if (uid == null) flowOf(null) else dao.profile(uid).map { it?.toProfile() }
    }

    private fun requireUser(): AuthUser = authState.value.user ?: throw AuthRequiredException()

    /**
     * Downloads the profile. If the document is missing it is created here from the account data.
     * This is the only place that creates it, so a registration that was interrupted after the account
     * was created (no network, app killed) repairs itself on the next refresh.
     */
    suspend fun refresh() {
        val user = requireUser()
        val dto = remote.load(user.uid) ?: remote.createIfMissing(user.uid, ProfileDto(user.nameOrEmail, user.email, user.createdAt))
        save(user, dto)
    }

    /** The server is updated first: if it fails, the cached profile is not changed. */
    suspend fun updateName(name: String) {
        val user = requireUser()
        remote.createIfMissing(user.uid, ProfileDto(name, user.email, user.createdAt)).let { stored ->
            if (stored.displayName != name) remote.updateName(user.uid, name)
            save(user, stored.copy(displayName = name))
        }
    }

    private suspend fun save(user: AuthUser, dto: ProfileDto) =
        dao.saveProfile(ProfileEntity(user.uid, dto.displayName, dto.email, dto.createdAt, syncedAt = clock()))
}

private fun ProfileEntity.toProfile() = UserProfile(uid, displayName, email, createdAt, syncedAt)
