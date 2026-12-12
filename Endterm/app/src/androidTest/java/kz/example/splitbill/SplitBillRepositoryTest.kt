package kz.example.splitbill

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kz.example.splitbill.data.ActivityEntity
import kz.example.splitbill.data.AppDatabase
import kz.example.splitbill.data.AuthRequiredException
import kz.example.splitbill.data.BillEntity
import kz.example.splitbill.data.LEGACY_OWNER
import kz.example.splitbill.data.SplitBillRepository
import kz.example.splitbill.model.ActivityStats
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.AuthUser
import kz.example.splitbill.model.DebtSummary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The repository with a real (in-memory) Room database: CRUD, relations, roles and isolation of accounts. */
@RunWith(AndroidJUnit4::class)
class SplitBillRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
    private val session = MutableStateFlow<AuthState>(AuthState.Guest)
    private var now = 1_000 * ActivityStats.DAY
    private val repository = SplitBillRepository(db.dao(), session) { now }

    @After fun close() = db.close()

    private suspend fun signIn(uid: String) {
        session.value = AuthState.Authenticated(AuthUser(uid, "$uid@mail.kz", uid, null))
        repository.saveSelf(uid, uid)
    }

    /** 3000 ₸ paid by the user and shared with one friend: the friend owes 1500 ₸. */
    private suspend fun createBill(title: String): Long {
        val me = repository.friends.first().first { it.isMe }
        val friend = repository.addFriend("Friend of $title")
        val id = repository.saveBill(null, title, "", 0, me.id, listOf(me.id, friend))
        repository.saveItem(id, null, "Pizza", 1500, 2, emptySet())
        return id
    }

    @Test fun billCrud() = runBlocking {
        signIn("A")
        val id = createBill("Dinner")
        var bill = repository.bill(id).first()!!
        assertEquals(3000, bill.total)
        assertEquals(listOf("A", "Friend of Dinner"), bill.participants.map { it.name })
        assertEquals(1500, bill.outstandingAmount)

        // update
        repository.saveBill(id, "Supper", "Almaty", 10, bill.payer!!.id, bill.participants.map { it.id })
        repository.saveItem(id, bill.items.single().id, "Pasta", 2000, 1, setOf(bill.participants[1].id))
        bill = repository.bill(id).first()!!
        assertEquals("Supper", bill.title)
        assertEquals(2200, bill.outstandingAmount)

        // repay
        repository.setRepaid(id, bill.participants[1].id, true, 2200)
        assertTrue(repository.bill(id).first()!!.isSettled)

        // delete → trash → restore → delete forever
        repository.moveBillToTrash(id)
        assertNull(repository.bill(id).first())
        assertEquals(listOf(id), repository.trash.first().map { it.id })
        repository.restoreBill(id)
        assertNotNull(repository.bill(id).first())
        repository.deleteBillForever(id)
        assertTrue(repository.bills.first().isEmpty())
        assertEquals(1, db.dao().countOwnFriends(listOf(bill.participants[1].id), "A")) // friends are not deleted with a bill
    }

    @Test fun guestReadsNothingAndCannotWrite() = runBlocking {
        signIn("A")
        val id = createBill("Dinner")
        session.value = AuthState.Guest
        assertTrue(repository.bills.first().isEmpty())
        assertTrue(repository.friends.first().isEmpty())
        assertTrue(repository.activity.first().isEmpty())
        val writes = listOf<suspend () -> Unit>(
            { repository.addFriend("X") },
            { repository.saveBill(null, "X", "", 0, null, emptyList()) },
            { repository.saveItem(id, null, "X", 1, 1, emptySet()) },
            { repository.moveBillToTrash(id) },
            { repository.deleteBillForever(id) },
            { repository.clearHistory() }
        )
        writes.forEach { write -> assertTrue(runCatching { write() }.exceptionOrNull() is AuthRequiredException) }
    }

    @Test fun accountsAreIsolated() = runBlocking {
        signIn("A")
        val billOfA = createBill("Dinner of A")
        val friendOfA = repository.friends.first().first { !it.isMe }

        signIn("B")
        assertEquals(listOf("B"), repository.friends.first().map { it.name })
        assertTrue(repository.bills.first().isEmpty())
        assertTrue(repository.activity.first().isEmpty())
        assertNull(repository.bill(billOfA).first())

        // Even with a known id, B cannot change the data of A.
        repository.moveBillToTrash(billOfA)
        repository.deleteBillForever(billOfA)
        repository.saveItem(billOfA, null, "Hack", 1, 1, emptySet())
        repository.renameFriend(friendOfA.id, "Hack")
        assertFalse(repository.deleteFriend(friendOfA.id))
        val me = repository.friends.first().single()
        assertTrue(runCatching { repository.saveBill(null, "Hack", "", 0, me.id, listOf(me.id, friendOfA.id)) }.isFailure)
        assertTrue(runCatching { repository.saveBill(billOfA, "Hack", "", 0, me.id, listOf(me.id)) }.isFailure)
        createBill("Dinner of B")
        repository.clearHistory()

        signIn("A")
        val bill = repository.bills.first().single()
        assertEquals("Dinner of A", bill.title)
        assertEquals(listOf("Pizza"), bill.items.map { it.title })
        assertEquals("Friend of Dinner of A", repository.friends.first().first { !it.isMe }.name)
        assertEquals(3, repository.activity.first().size) // friend, bill, item
    }

    @Test fun legacyDataWithoutOwnerIsNotGivenToAnyone() = runBlocking {
        db.dao().insertBill(BillEntity(0, LEGACY_OWNER, "Old", "", 1, 0, null))
        db.dao().insertActivity(ActivityEntity(ownerId = LEGACY_OWNER, createdAt = 1, type = "BILL_CREATED", billId = 1, text = "Old"))
        signIn("A")
        assertTrue(repository.bills.first().isEmpty())
        assertTrue(repository.activity.first().isEmpty())
    }

    @Test fun debtSummaryIsCountedFromTheDatabase() = runBlocking {
        signIn("A")
        createBill("One")
        val second = createBill("Two")
        signIn("B")
        createBill("Other account")
        assertEquals(DebtSummary(2, 3000, 0, 0), repository.debtSummary("A"))

        signIn("A")
        repository.moveBillToTrash(second)
        assertEquals(DebtSummary(1, 1500, 0, 0), repository.debtSummary("A"))
    }

    @Test fun onlyExpiredTrashIsPurgedAndHistoryGoesToTheOwner() = runBlocking {
        signIn("A")
        val old = createBill("Old")
        repository.moveBillToTrash(old)
        now += 20 * ActivityStats.DAY
        val recent = createBill("Recent")
        repository.moveBillToTrash(recent)
        assertEquals(0, repository.purgeOldTrash())

        now += 11 * ActivityStats.DAY // "Old" has been in the trash for 31 days, "Recent" for 11
        signIn("B")
        assertEquals(1, repository.purgeOldTrash()) // no matter who is signed in
        assertTrue(repository.activity.first().isEmpty())

        signIn("A")
        assertEquals(listOf("Recent"), repository.trash.first().map { it.title })
        assertEquals("BILL_PURGED", repository.activity.first().first().type.name)
        repository.restoreBill(recent)
        assertEquals(listOf("Recent"), repository.bills.first().map { it.title })
    }
}
