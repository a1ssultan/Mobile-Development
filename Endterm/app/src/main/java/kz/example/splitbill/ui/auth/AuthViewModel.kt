package kz.example.splitbill.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kz.example.splitbill.data.AuthException
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.model.AuthValidator

enum class AuthField { NAME, EMAIL, PASSWORD, CONFIRMATION }

data class AuthUiState(
    val values: Map<AuthField, String> = emptyMap(),
    /** Validation errors under the fields; they appear after the first attempt to submit. */
    val errors: Map<AuthField, String> = emptyMap(),
    val submitting: Boolean = false,
    /** An error of the whole request: wrong password, no network, etc. */
    val failure: String? = null
) {
    operator fun get(field: AuthField): String = values[field].orEmpty()
}

/**
 * Used by LoginScreen and RegisterScreen (each screen gets its own instance).
 * There is no "success" state: a successful request changes AuthRepository.authState, and the navigation reacts to it.
 * The password lives only in memory and is never written to SavedStateHandle.
 */
class AuthViewModel(private val repository: AuthRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun onChange(field: AuthField, value: String) = _uiState.update {
        it.copy(values = it.values + (field to value), errors = it.errors - field, failure = null)
    }

    fun signIn() {
        val state = _uiState.value
        submit(
            AuthField.EMAIL to AuthValidator.email(state[AuthField.EMAIL]),
            AuthField.PASSWORD to AuthValidator.existingPassword(state[AuthField.PASSWORD])
        ) { repository.signIn(state[AuthField.EMAIL].trim(), state[AuthField.PASSWORD]) }
    }

    fun register() {
        val state = _uiState.value
        submit(
            AuthField.NAME to AuthValidator.name(state[AuthField.NAME]),
            AuthField.EMAIL to AuthValidator.email(state[AuthField.EMAIL]),
            AuthField.PASSWORD to AuthValidator.newPassword(state[AuthField.PASSWORD]),
            AuthField.CONFIRMATION to AuthValidator.confirmation(state[AuthField.PASSWORD], state[AuthField.CONFIRMATION])
        ) { repository.register(state[AuthField.NAME].trim(), state[AuthField.EMAIL].trim(), state[AuthField.PASSWORD]) }
    }

    private fun submit(vararg checks: Pair<AuthField, String?>, request: suspend () -> Unit) {
        if (_uiState.value.submitting) return // a double tap must not send two requests
        val errors = checks.mapNotNull { (field, error) -> error?.let { field to it } }.toMap()
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(errors = errors, failure = null) }
            return
        }
        _uiState.update { it.copy(submitting = true, errors = emptyMap(), failure = null) }
        viewModelScope.launch {
            val failure = try {
                request()
                null
            } catch (e: AuthException) {
                e.message
            }
            _uiState.update { it.copy(submitting = false, failure = failure) }
        }
    }
}
