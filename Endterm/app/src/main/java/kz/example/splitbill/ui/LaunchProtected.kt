package kz.example.splitbill.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kz.example.splitbill.data.AuthRequiredException

/**
 * Starts an action that needs an account. If the session ended a moment earlier, the repository refuses to write;
 * the action is dropped without a crash, because RequireAccount has already replaced the screen with the sign-in offer.
 */
fun ViewModel.launchProtected(block: suspend CoroutineScope.() -> Unit): Job = viewModelScope.launch {
    try {
        block()
    } catch (_: AuthRequiredException) {
    }
}
