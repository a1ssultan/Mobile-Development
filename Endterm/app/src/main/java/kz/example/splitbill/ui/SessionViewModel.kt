package kz.example.splitbill.ui

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.model.AuthState

/** State of the whole app window: who is using the app and what a tapped notification asks to open. */
class SessionViewModel(auth: AuthRepository) : ViewModel() {
    val authState: StateFlow<AuthState> = auth.authState

    private val _openBalancesOf = MutableStateFlow<String?>(null)
    val openBalancesOf: StateFlow<String?> = _openBalancesOf.asStateFlow()

    fun onNotificationTap(uid: String) { _openBalancesOf.value = uid }
    fun onBalancesOpened() { _openBalancesOf.value = null }
}
