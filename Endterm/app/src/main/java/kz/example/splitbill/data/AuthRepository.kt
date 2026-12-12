package kz.example.splitbill.data

import kotlinx.coroutines.flow.StateFlow
import kz.example.splitbill.model.AuthState

/** Implemented by FirebaseAuthRepository; tests use a fake, so ViewModels and repositories do not depend on Firebase. */
interface AuthRepository {
    /** Loading until the saved session is restored, then Guest or Authenticated. */
    val authState: StateFlow<AuthState>

    /** Both throw [AuthException] with a message for the user. A successful call changes [authState]. */
    suspend fun signIn(email: String, password: String)
    suspend fun register(name: String, email: String, password: String)

    fun signOut()
}

class AuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** A guest tried to use a feature that needs an account. */
class AuthRequiredException : Exception("Войдите в аккаунт, чтобы продолжить")
