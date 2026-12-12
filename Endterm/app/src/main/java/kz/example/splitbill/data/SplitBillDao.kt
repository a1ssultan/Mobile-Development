package kz.example.splitbill.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SplitBillDao {
    // Every query takes the ownerId (Firebase UID), so one account can never read or change the rows of another.
    // Queries that return a Flow are re-run by Room whenever one of their tables changes.
    @Query("SELECT * FROM friends WHERE ownerId = :ownerId ORDER BY isMe DESC, name COLLATE NOCASE")
    abstract fun friends(ownerId: String): Flow<List<FriendEntity>>

    @Transaction
    @Query("SELECT * FROM bills WHERE ownerId = :ownerId ORDER BY createdAt DESC")
    abstract fun bills(ownerId: String): Flow<List<BillWithDetails>>

    @Insert abstract suspend fun insertFriend(friend: FriendEntity): Long
    @Update abstract suspend fun updateFriend(friend: FriendEntity)
    @Query("DELETE FROM friends WHERE id = :id AND ownerId = :ownerId") abstract suspend fun deleteFriend(id: Long, ownerId: String)
    @Query("SELECT * FROM friends WHERE id = :id AND ownerId = :ownerId") abstract suspend fun friend(id: Long, ownerId: String): FriendEntity?
    @Query("SELECT * FROM friends WHERE isMe = 1 AND ownerId = :ownerId") abstract suspend fun self(ownerId: String): FriendEntity?
    @Query("SELECT COUNT(*) FROM friends WHERE id IN (:ids) AND ownerId = :ownerId") abstract suspend fun countOwnFriends(ids: List<Long>, ownerId: String): Int
    @Query("SELECT COUNT(*) FROM bill_participants WHERE friendId = :id") abstract suspend fun billCountOf(id: Long): Int

    @Insert abstract suspend fun insertBill(bill: BillEntity): Long
    @Update abstract suspend fun updateBill(bill: BillEntity)
    @Query("SELECT * FROM bills WHERE id = :id AND ownerId = :ownerId") abstract suspend fun bill(id: Long, ownerId: String): BillEntity?
    @Query("DELETE FROM bills WHERE id = :id AND ownerId = :ownerId") abstract suspend fun deleteBill(id: Long, ownerId: String)
    @Query("UPDATE bills SET deletedAt = :time WHERE id = :id AND ownerId = :ownerId") abstract suspend fun setDeletedAt(id: Long, ownerId: String, time: Long?)
    @Query("SELECT * FROM bills WHERE ownerId = :ownerId AND deletedAt IS NOT NULL") abstract suspend fun trashed(ownerId: String): List<BillEntity>
    @Query("UPDATE bills SET servicePercent = :percent WHERE id = :id AND ownerId = :ownerId") abstract suspend fun setServicePercent(id: Long, ownerId: String, percent: Int)

    /** Used by the background cleanup for all accounts on the device; rows without an owner are never touched. */
    @Query("SELECT * FROM bills WHERE ownerId != '' AND deletedAt IS NOT NULL AND deletedAt < :before")
    abstract suspend fun expiredTrash(before: Long): List<BillEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun insertParticipants(rows: List<ParticipantEntity>)
    @Query("DELETE FROM bill_participants WHERE billId = :billId AND friendId NOT IN (:keep)")
    abstract suspend fun removeParticipantsExcept(billId: Long, keep: List<Long>)
    @Query("DELETE FROM item_shares WHERE friendId NOT IN (:keep) AND itemId IN (SELECT id FROM items WHERE billId = :billId)")
    abstract suspend fun removeItemSharesExcept(billId: Long, keep: List<Long>)
    @Query("DELETE FROM repayments WHERE billId = :billId AND friendId NOT IN (:keep)")
    abstract suspend fun removeRepaymentsExcept(billId: Long, keep: List<Long>)

    // Items and repayments have no ownerId of their own: the repository checks the owner of the bill first.
    @Insert abstract suspend fun insertItem(item: ItemEntity): Long
    @Update abstract suspend fun updateItem(item: ItemEntity)
    @Query("DELETE FROM items WHERE id = :id AND billId = :billId") abstract suspend fun deleteItem(id: Long, billId: Long)
    @Query("SELECT COUNT(*) FROM items WHERE id = :id AND billId = :billId") abstract suspend fun itemExists(id: Long, billId: Long): Int
    @Insert abstract suspend fun insertItemShares(rows: List<ItemShareEntity>)
    @Query("DELETE FROM item_shares WHERE itemId = :itemId") abstract suspend fun clearItemShares(itemId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun insertRepayment(row: RepaymentEntity)
    @Query("DELETE FROM repayments WHERE billId = :billId AND friendId = :friendId") abstract suspend fun deleteRepayment(billId: Long, friendId: Long)
    @Query("DELETE FROM repayments WHERE billId = :billId") abstract suspend fun clearRepayments(billId: Long)

    // Activity history
    @Query("SELECT * FROM activity WHERE ownerId = :ownerId ORDER BY createdAt DESC, id DESC") abstract fun activity(ownerId: String): Flow<List<ActivityEntity>>
    @Insert abstract suspend fun insertActivity(row: ActivityEntity): Long
    @Query("DELETE FROM activity WHERE ownerId = :ownerId") abstract suspend fun clearActivity(ownerId: String)

    /** Every account has exactly one friend with isMe = true; its name follows the profile. */
    @Transaction
    open suspend fun saveSelf(ownerId: String, name: String) {
        val self = self(ownerId)
        if (self == null) insertFriend(FriendEntity(ownerId = ownerId, name = name, isMe = true))
        else if (self.name != name) updateFriend(self.copy(name = name))
    }

    /** Creates or updates a bill together with its participants in one transaction. */
    @Transaction
    open suspend fun saveBill(bill: BillEntity, participantIds: List<Long>): Long {
        val id = if (bill.id == 0L) insertBill(bill) else bill.id.also { updateBill(bill) }
        removeParticipantsExcept(id, participantIds)
        removeItemSharesExcept(id, participantIds)
        removeRepaymentsExcept(id, participantIds)
        insertParticipants(participantIds.map { ParticipantEntity(id, it) })
        return id
    }

    @Transaction
    open suspend fun saveItem(item: ItemEntity, sharedBy: Set<Long>): Long {
        val id = if (item.id == 0L) insertItem(item) else item.id.also { updateItem(item) }
        clearItemShares(id)
        insertItemShares(sharedBy.map { ItemShareEntity(id, it) })
        return id
    }
}
