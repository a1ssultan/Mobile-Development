package kz.example.splitbill.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FriendEntity::class, BillEntity::class, ParticipantEntity::class, ItemEntity::class, ItemShareEntity::class,
        RepaymentEntity::class, ActivityEntity::class,
        CurrencyRateEntity::class, ProfileEntity::class, ReminderSettingsEntity::class
    ],
    version = 3,
    exportSchema = true // app/schemas/*.json, used by MigrationTest
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SplitBillDao
    abstract fun currencyDao(): CurrencyRateDao
    abstract fun userDao(): UserDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "splitbill.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}

/** HW3: soft delete (trash) for bills and the activity history table. Existing data is kept. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE bills ADD COLUMN deletedAt INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `activity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "`type` TEXT NOT NULL, `billId` INTEGER, `text` TEXT NOT NULL, `amount` INTEGER)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_createdAt` ON `activity` (`createdAt`)")
    }
}

/**
 * Endterm: accounts, cached currency rates, cached profiles and reminder settings.
 * Old rows get the empty [LEGACY_OWNER]: nothing is deleted, and nothing is given to whoever happens to sign in first.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (table in listOf("friends", "bills", "activity")) {
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `ownerId` TEXT NOT NULL DEFAULT '$LEGACY_OWNER'")
        }
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_friends_ownerId` ON `friends` (`ownerId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bills_ownerId` ON `bills` (`ownerId`)")
        db.execSQL("DROP INDEX IF EXISTS `index_activity_createdAt`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_ownerId_createdAt` ON `activity` (`ownerId`, `createdAt`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `currency_rates` (`code` TEXT NOT NULL, `kztPerUnit` REAL NOT NULL, `updatedAt` INTEGER, " +
                "`fetchedAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, PRIMARY KEY(`code`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `user_profiles` (`uid` TEXT NOT NULL, `displayName` TEXT NOT NULL, `email` TEXT NOT NULL, " +
                "`createdAt` INTEGER, `syncedAt` INTEGER NOT NULL, PRIMARY KEY(`uid`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `reminder_settings` (`ownerId` TEXT NOT NULL, `enabled` INTEGER NOT NULL, " +
                "`lastReminderAt` INTEGER, PRIMARY KEY(`ownerId`))"
        )
    }
}
