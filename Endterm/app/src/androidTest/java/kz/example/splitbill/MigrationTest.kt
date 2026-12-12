package kz.example.splitbill

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kz.example.splitbill.data.AppDatabase
import kz.example.splitbill.data.LEGACY_OWNER
import kz.example.splitbill.data.MIGRATION_1_2
import kz.example.splitbill.data.MIGRATION_2_3
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The schemas 1.json and 2.json were exported from the code of Midterm and HW_3/HW_4. Room validates every migrated table. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)
    private val name = "migration-test"

    private fun SupportSQLiteDatabase.insertOldData() {
        execSQL("INSERT INTO friends (id, name, isMe) VALUES (1, 'Me', 1), (2, 'Ali', 0)")
        execSQL("INSERT INTO bills (id, title, place, createdAt, servicePercent, payerId) VALUES (1, 'Old bill', '', 5, 10, 1)")
        execSQL("INSERT INTO bill_participants (billId, friendId) VALUES (1, 1), (1, 2)")
        execSQL("INSERT INTO items (id, billId, title, price, quantity) VALUES (1, 1, 'Pizza', 3000, 1)")
        execSQL("INSERT INTO item_shares (itemId, friendId) VALUES (1, 2)")
        execSQL("INSERT INTO repayments (billId, friendId) VALUES (1, 2)")
    }

    private fun SupportSQLiteDatabase.single(sql: String): String = query(sql).use { it.moveToFirst(); it.getString(0) }

    private fun SupportSQLiteDatabase.checkNothingIsLostAndOwnerIsUnknown() {
        assertEquals("Old bill", single("SELECT title FROM bills WHERE id = 1"))
        for ((table, count) in mapOf("friends" to 2, "bills" to 1, "bill_participants" to 2, "items" to 1, "item_shares" to 1, "repayments" to 1)) {
            assertEquals(table, "$count", single("SELECT COUNT(*) FROM $table"))
        }
        assertEquals("0", single("SELECT COUNT(*) FROM bills WHERE ownerId != '$LEGACY_OWNER'"))
        assertEquals("0", single("SELECT COUNT(*) FROM friends WHERE ownerId != '$LEGACY_OWNER'"))
    }

    @Test fun from1To3() {
        helper.createDatabase(name, 1).use { it.insertOldData() }
        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_1_2, MIGRATION_2_3).use { it.checkNothingIsLostAndOwnerIsUnknown() }
    }

    @Test fun from2To3() {
        helper.createDatabase(name, 2).use {
            it.insertOldData()
            it.execSQL("INSERT INTO activity (createdAt, type, billId, text) VALUES (5, 'BILL_CREATED', 1, 'Created')")
        }
        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3).use {
            it.checkNothingIsLostAndOwnerIsUnknown()
            assertEquals("Created", it.single("SELECT text FROM activity"))
        }
    }
}
