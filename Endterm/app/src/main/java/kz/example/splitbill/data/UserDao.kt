package kz.example.splitbill.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM user_profiles WHERE uid = :uid") fun profile(uid: String): Flow<ProfileEntity?>
    @Upsert suspend fun saveProfile(profile: ProfileEntity)

    @Query("SELECT * FROM reminder_settings WHERE ownerId = :uid") fun reminderSettings(uid: String): Flow<ReminderSettingsEntity?>
    @Upsert suspend fun saveReminderSettings(settings: ReminderSettingsEntity)
}
