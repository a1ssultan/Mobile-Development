package kz.example.splitbill.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class ReminderSettings(val enabled: Boolean = true, val lastReminderAt: Long? = null)

/** Debt reminder preferences. Stored per account, so one user's choice does not affect another. */
class ReminderSettingsRepository(private val dao: UserDao) {
    fun settings(uid: String): Flow<ReminderSettings> =
        dao.reminderSettings(uid).map { row -> row?.let { ReminderSettings(it.enabled, it.lastReminderAt) } ?: ReminderSettings() }

    suspend fun setEnabled(uid: String, enabled: Boolean) = save(uid) { it.copy(enabled = enabled) }

    suspend fun reminderShown(uid: String, at: Long) = save(uid) { it.copy(lastReminderAt = at) }

    private suspend fun save(uid: String, change: (ReminderSettings) -> ReminderSettings) {
        val new = change(settings(uid).first())
        dao.saveReminderSettings(ReminderSettingsEntity(uid, new.enabled, new.lastReminderAt))
    }
}
