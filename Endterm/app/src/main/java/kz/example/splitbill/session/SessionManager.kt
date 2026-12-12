package kz.example.splitbill.session

import android.util.Log
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kz.example.splitbill.data.AuthRepository
import kz.example.splitbill.data.AuthRequiredException
import kz.example.splitbill.data.ProfileException
import kz.example.splitbill.data.ProfileRepository
import kz.example.splitbill.data.ReminderSettingsRepository
import kz.example.splitbill.data.SplitBillRepository
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.AuthUser
import kz.example.splitbill.notifications.DebtNotifications
import kz.example.splitbill.work.ReminderScheduler

/**
 * Reacts to sign-in and sign-out in one place, for the whole life of the app process:
 * prepares the local data of the account, and turns debt reminders on and off.
 */
class SessionManager(
    private val auth: AuthRepository,
    private val repository: SplitBillRepository,
    private val profiles: ProfileRepository,
    private val reminderSettings: ReminderSettingsRepository,
    private val scheduler: ReminderScheduler,
    private val notifier: DebtNotifications
) {
    /** collectLatest: when the session changes, everything started for the previous account is cancelled. */
    suspend fun run() = auth.authState.collectLatest { state ->
        when (state) {
            AuthState.Loading -> Unit
            AuthState.Guest -> {
                scheduler.cancelDebtReminders()
                notifier.cancel()
            }
            is AuthState.Authenticated -> serve(state.user)
        }
    }

    private suspend fun serve(user: AuthUser) = coroutineScope {
        val cached = profiles.profile.first()
        repository.saveSelf(user.uid, cached?.displayName ?: user.nameOrEmail)

        // First sign-in on this device. Later the profile is refreshed when the Profile screen is opened.
        if (cached == null) launch {
            try {
                profiles.refresh()
            } catch (e: ProfileException) {
                Log.w("SessionManager", "Profile is not loaded yet, the Profile screen will retry", e)
            } catch (e: AuthRequiredException) {
                Log.w("SessionManager", "Signed out before the profile was loaded")
            }
        }
        launch {
            profiles.profile.filterNotNull().map { it.displayName }.distinctUntilChanged().collect { repository.saveSelf(user.uid, it) }
        }
        reminderSettings.settings(user.uid).map { it.enabled }.distinctUntilChanged().collect { enabled ->
            if (enabled) scheduler.scheduleDebtReminders()
            else {
                scheduler.cancelDebtReminders()
                notifier.cancel()
            }
        }
    }
}
