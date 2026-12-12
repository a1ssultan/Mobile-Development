package kz.example.splitbill.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.data.ProfileException
import kz.example.splitbill.data.ProfileRepository
import kz.example.splitbill.data.ReminderSettings
import kz.example.splitbill.data.ReminderSettingsRepository
import kz.example.splitbill.model.AuthValidator
import kz.example.splitbill.model.ReminderOutcome
import kz.example.splitbill.model.UserProfile
import kz.example.splitbill.model.user
import kz.example.splitbill.ui.launchProtected
import kz.example.splitbill.work.ReminderScheduler

sealed interface ProfileUiState {
    data object Loading : ProfileUiState
    /** Nothing is cached and the request failed. */
    data class Error(val message: String) : ProfileUiState
    /** [warning] is set when the last refresh failed and the cached profile is shown. */
    data class Ready(val profile: UserProfile, val refreshing: Boolean, val warning: String?) : ProfileUiState
}

/** Dialog for changing the name. */
data class NameEditor(val name: String, val saving: Boolean = false, val error: String? = null)

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel(
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
    private val reminderSettings: ReminderSettingsRepository,
    private val scheduler: ReminderScheduler
) : ViewModel() {

    private data class Request(val running: Boolean = false, val error: String? = null)
    private val request = MutableStateFlow(Request())

    val uiState: StateFlow<ProfileUiState> = combine(profiles.profile, request) { profile, request ->
        when {
            profile != null -> ProfileUiState.Ready(profile, request.running, request.error)
            request.error != null -> ProfileUiState.Error(request.error)
            else -> ProfileUiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState.Loading)

    val reminders: StateFlow<ReminderSettings> = auth.authState
        .flatMapLatest { state -> state.user?.let { reminderSettings.settings(it.uid) } ?: flowOf(ReminderSettings()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReminderSettings())

    private val _editor = MutableStateFlow<NameEditor?>(null)
    val editor: StateFlow<NameEditor?> = _editor.asStateFlow()

    private val _checkingDebts = MutableStateFlow(false)
    val checkingDebts: StateFlow<Boolean> = _checkingDebts.asStateFlow()

    /** One-off message for the snackbar; the screen clears it after showing. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    /** Called when the screen opens, and by the Refresh and Retry buttons. */
    fun refresh() {
        if (request.value.running) return
        request.value = Request(running = true)
        launchProtected {
            val error = try {
                profiles.refresh()
                null
            } catch (e: ProfileException) {
                e.message
            }
            request.value = Request(error = error)
        }
    }

    fun startEditing() {
        val profile = (uiState.value as? ProfileUiState.Ready)?.profile ?: return
        _editor.value = NameEditor(profile.displayName)
    }

    fun onNameChange(value: String) { _editor.value = _editor.value?.copy(name = value.take(AuthValidator.MAX_NAME), error = null) }
    fun cancelEditing() { _editor.value = null }

    fun saveName() {
        val editor = _editor.value ?: return
        if (editor.saving) return
        val error = AuthValidator.name(editor.name)
        if (error != null) {
            _editor.value = editor.copy(error = error)
            return
        }
        _editor.value = editor.copy(saving = true, error = null)
        launchProtected {
            try {
                profiles.updateName(editor.name.trim())
                _editor.value = null
                request.value = Request() // the server has just answered, an old error is no longer true
                _message.value = "Имя сохранено"
            } catch (e: ProfileException) {
                _editor.value = editor.copy(saving = false, error = e.message)
            }
        }
    }

    fun setReminders(enabled: Boolean) {
        val uid = auth.authState.value.user?.uid ?: return
        launchProtected { reminderSettings.setEnabled(uid, enabled) } // SessionManager sees the change and updates WorkManager
    }

    /** Runs DebtReminderWorker immediately instead of waiting for its daily run. */
    fun checkDebtsNow() {
        if (_checkingDebts.value) return
        _checkingDebts.value = true
        launchProtected {
            _message.value = when (scheduler.checkDebtsNow()) {
                ReminderOutcome.SENT -> "Уведомление отправлено"
                ReminderOutcome.NO_DEBTS -> "У вас нет невозвращённых долгов"
                ReminderOutcome.NO_PERMISSION -> "Уведомления запрещены. Разрешите их, чтобы получать напоминания."
                ReminderOutcome.DISABLED -> "Напоминания выключены"
                else -> "Не удалось проверить долги. Попробуйте ещё раз."
            }
            _checkingDebts.value = false
        }
    }

    fun signOut() = auth.signOut()
}
