package kz.example.splitbill.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Owner of the rows created before accounts existed (database versions 1 and 2).
 * No Firebase UID is empty, so these rows are kept in the database but never shown to any account.
 */
const val LEGACY_OWNER = ""

/** ownerId is the Firebase UID of the account the row belongs to. Every query filters by it. */
@Entity(tableName = "friends", indices = [Index("ownerId")])
data class FriendEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerId: String,
    val name: String,
    val isMe: Boolean = false
)

@Entity(
    tableName = "bills",
    foreignKeys = [ForeignKey(FriendEntity::class, ["id"], ["payerId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("payerId"), Index("ownerId")]
)
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerId: String,
    val title: String,
    val place: String,
    val createdAt: Long,
    val servicePercent: Int,
    val payerId: Long?,
    /** Set when the bill is moved to the trash; null for active bills. */
    val deletedAt: Long? = null
)

@Entity(
    tableName = "bill_participants",
    primaryKeys = ["billId", "friendId"],
    foreignKeys = [
        ForeignKey(BillEntity::class, ["id"], ["billId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FriendEntity::class, ["id"], ["friendId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("friendId")]
)
data class ParticipantEntity(val billId: Long, val friendId: Long)

@Entity(
    tableName = "items",
    foreignKeys = [ForeignKey(BillEntity::class, ["id"], ["billId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("billId")]
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billId: Long,
    val title: String,
    val price: Long,
    val quantity: Int
)

/** Who shares an item. No rows for an item means it is split between everyone. */
@Entity(
    tableName = "item_shares",
    primaryKeys = ["itemId", "friendId"],
    foreignKeys = [
        ForeignKey(ItemEntity::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FriendEntity::class, ["id"], ["friendId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("friendId")]
)
data class ItemShareEntity(val itemId: Long, val friendId: Long)

/** A row means the friend has returned their share of the bill to the payer. */
@Entity(
    tableName = "repayments",
    primaryKeys = ["billId", "friendId"],
    foreignKeys = [
        ForeignKey(BillEntity::class, ["id"], ["billId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FriendEntity::class, ["id"], ["friendId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("friendId")]
)
data class RepaymentEntity(val billId: Long, val friendId: Long)

/**
 * One entry of the activity history. It has no foreign key on purpose:
 * the history must survive even after the bill or friend it mentions is deleted forever.
 */
@Entity(tableName = "activity", indices = [Index("ownerId", "createdAt")])
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerId: String,
    val createdAt: Long,
    val type: String,
    val billId: Long?,
    val text: String,
    val amount: Long? = null
)

/** Cache of the REST API. Public data without an owner: guests and all accounts share it. */
@Entity(tableName = "currency_rates")
data class CurrencyRateEntity(
    @PrimaryKey val code: String,
    val kztPerUnit: Double,
    val updatedAt: Long?,
    val fetchedAt: Long,
    val expiresAt: Long
)

/** Cache of the Firestore document users/{uid}, so the profile is available offline. */
@Entity(tableName = "user_profiles")
data class ProfileEntity(
    @PrimaryKey val uid: String,
    val displayName: String,
    val email: String,
    val createdAt: Long?,
    val syncedAt: Long
)

/** Debt reminder settings, separate for every account. */
@Entity(tableName = "reminder_settings")
data class ReminderSettingsEntity(
    @PrimaryKey val ownerId: String,
    val enabled: Boolean = true,
    val lastReminderAt: Long? = null
)

// ---- Relations: Room loads a bill with everything that belongs to it in one transaction ----

data class ItemWithShares(
    @Embedded val item: ItemEntity,
    @Relation(parentColumn = "id", entityColumn = "itemId") val shares: List<ItemShareEntity>
)

data class BillWithDetails(
    @Embedded val bill: BillEntity,
    /** Many-to-one: who paid. */
    @Relation(parentColumn = "payerId", entityColumn = "id") val payer: FriendEntity?,
    /** Many-to-many through the bill_participants table. */
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(ParticipantEntity::class, parentColumn = "billId", entityColumn = "friendId")
    ) val participants: List<FriendEntity>,
    /** One-to-many, with nested item_shares. */
    @Relation(entity = ItemEntity::class, parentColumn = "id", entityColumn = "billId") val items: List<ItemWithShares>,
    @Relation(parentColumn = "id", entityColumn = "billId") val repayments: List<RepaymentEntity>
)
