package kz.example.splitbill.data.remote.firebase

import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kz.example.splitbill.data.AuthException
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.AuthUser

/**
 * Email/password accounts in Firebase Authentication. Firebase keeps the session (refresh token) in the app's
 * private storage and restores it after a restart; the app itself never stores the password.
 *
 * [auth] is null when google-services.json is missing: the app then works in the guest mode only.
 */
class FirebaseAuthRepository(private val auth: FirebaseAuth?) : AuthRepository {

    private val _authState = MutableStateFlow<AuthState>(if (auth == null) AuthState.Guest else AuthState.Loading)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    /** While true, the listener is ignored: the new user becomes visible only after their name is saved too. */
    @Volatile private var registering = false

    init {
        // Called once right after the saved session is restored, and then on every sign-in and sign-out.
        auth?.addAuthStateListener { if (!registering) publish(it.currentUser) }
    }

    private fun publish(user: FirebaseUser?) {
        _authState.value = if (user == null) AuthState.Guest
        else AuthState.Authenticated(AuthUser(user.uid, user.email.orEmpty(), user.displayName, user.metadata?.creationTimestamp))
    }

    override suspend fun signIn(email: String, password: String): Unit = call { it.signInWithEmailAndPassword(email, password).await() }

    override suspend fun register(name: String, email: String, password: String): Unit = call { auth ->
        registering = true
        try {
            val user = auth.createUserWithEmailAndPassword(email, password).await().user
            try {
                user?.updateProfile(userProfileChangeRequest { displayName = name })?.await()
            } catch (e: FirebaseException) {
                // The account already exists, so this is not a registration error:
                // ProfileRepository takes the name from the email, and the user can change it in the profile.
            }
        } finally {
            registering = false
            publish(auth.currentUser)
        }
    }

    override fun signOut() {
        auth?.signOut()
    }

    private suspend fun call(block: suspend (FirebaseAuth) -> Unit) {
        val auth = auth ?: throw AuthException("Firebase не настроен: добавьте google-services.json (см. README)")
        try {
            block(auth)
        } catch (e: FirebaseException) {
            throw AuthException(messageFor(e), e)
        }
    }

    private fun messageFor(e: FirebaseException): String = when {
        // Authentication was not turned on in the Firebase project ("Get started" in the console was skipped).
        e.message.orEmpty().contains("CONFIGURATION_NOT_FOUND") -> authErrorMessage("CONFIGURATION_NOT_FOUND")
        e is FirebaseNetworkException -> "Нет подключения к интернету. Проверьте сеть и попробуйте ещё раз."
        e is FirebaseTooManyRequestsException -> "Слишком много попыток. Подождите немного и попробуйте снова."
        e is FirebaseAuthException -> authErrorMessage(e.errorCode)
        else -> authErrorMessage("")
    }
}

/** Firebase error code → text for the user. Wrong email and wrong password look the same on purpose: it does not reveal who has an account. */
internal fun authErrorMessage(code: String): String = when (code) {
    "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" -> "Неверный email или пароль"
    "ERROR_EMAIL_ALREADY_IN_USE" -> "Аккаунт с таким email уже есть. Войдите в него."
    "ERROR_INVALID_EMAIL" -> "Неверный формат email"
    "ERROR_WEAK_PASSWORD" -> "Слишком простой пароль"
    "ERROR_USER_DISABLED" -> "Этот аккаунт заблокирован"
    "ERROR_OPERATION_NOT_ALLOWED" -> "Вход по email выключен в настройках Firebase"
    "CONFIGURATION_NOT_FOUND" -> "В проекте Firebase не включена Authentication. Включите вход по Email/Password (см. README)."
    else -> "Не удалось выполнить запрос. Попробуйте ещё раз."
}
