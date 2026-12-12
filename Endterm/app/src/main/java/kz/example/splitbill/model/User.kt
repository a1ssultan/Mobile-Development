package kz.example.splitbill.model

/** The signed-in account as the authentication provider knows it. */
data class AuthUser(val uid: String, val email: String, val displayName: String?, val createdAt: Long?) {
    /** Used until the remote profile is loaded, or if the name was not saved during registration. */
    val nameOrEmail: String
        get() = (displayName?.trim()?.ifEmpty { null } ?: email.substringBefore('@').ifEmpty { "Я" }).take(AuthValidator.MAX_NAME)
}

/** The two roles of the app, plus Loading while the saved session is being restored. */
sealed interface AuthState {
    data object Loading : AuthState
    data object Guest : AuthState
    data class Authenticated(val user: AuthUser) : AuthState
}

val AuthState.user: AuthUser? get() = (this as? AuthState.Authenticated)?.user

/** Profile stored remotely in Cloud Firestore. syncedAt = when it was last received from the server. */
data class UserProfile(val uid: String, val displayName: String, val email: String, val createdAt: Long?, val syncedAt: Long)
