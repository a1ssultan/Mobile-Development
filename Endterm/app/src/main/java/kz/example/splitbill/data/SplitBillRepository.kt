package kz.example.splitbill.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kz.example.splitbill.model.Activity
import kz.example.splitbill.model.ActivityStats
import kz.example.splitbill.model.ActivityType
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.Bill
import kz.example.splitbill.model.BillItem
import kz.example.splitbill.model.DebtSummary
import kz.example.splitbill.model.Friend
import kz.example.splitbill.model.user

/**
 * Single source of truth for the UI. ViewModels never touch Room directly:
 * they get domain models (Bill, Friend, Activity) as Flows and call suspend functions to change data.
 * Every change is also written to the activity history.
 *
 * Access control: everything here belongs to the signed-in user. Reads follow the session (a guest gets empty lists,
 * switching the account switches the data), and every write throws [AuthRequiredException] for a guest,
 * even if some screen forgot to check the role.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SplitBillRepository(
    private val dao: SplitBillDao,
    private val authState: StateFlow<AuthState>,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private fun requireUser(): String = authState.value.user?.uid ?: throw AuthRequiredException()

    /** Runs [query] for the current user and restarts it when the account changes. */
    private fun <T> forUser(query: (String) -> Flow<List<T>>): Flow<List<T>> = authState
        .map { it.user?.uid }
        .distinctUntilChanged()
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else query(uid) }

    val friends: Flow<List<Friend>> = forUser(dao::friends).map { list -> list.map { it.toFriend() } }

    /** All bills, including the ones in the trash. */
    private val allBills: Flow<List<Bill>> = forUser(dao::bills).map { list -> list.map { it.toBill() } }

    /** Active bills: everything the Bills, Balances and Friends screens work with. */
    val bills: Flow<List<Bill>> = allBills.map { list -> list.filter { it.deletedAt == null } }

    /** Bills in the trash, most recently deleted first. */
    val trash: Flow<List<Bill>> = allBills.map { list ->
        list.filter { it.deletedAt != null }.sortedByDescending { it.deletedAt }
    }

    val activity: Flow<List<Activity>> = forUser(dao::activity).map { rows ->
        rows.map { Activity(it.id, it.createdAt, ActivityType.of(it.type), it.billId, it.text, it.amount) }
    }

    /** An active bill; emits null when it does not exist, was moved to the trash or belongs to another account. */
    fun bill(id: Long): Flow<Bill?> = bills.map { list -> list.firstOrNull { it.id == id } }

    fun now(): Long = clock()

    private suspend fun log(type: ActivityType, billId: Long?, text: String, amount: Long? = null, ownerId: String = requireUser()) {
        dao.insertActivity(ActivityEntity(ownerId = ownerId, createdAt = clock(), type = type.name, billId = billId, text = text, amount = amount))
    }

    /** The bill if it belongs to the current user. Every write to a bill, its items or repayments starts here. */
    private suspend fun ownBill(id: Long): BillEntity? = dao.bill(id, requireUser())

    // ---- Bills ----

    suspend fun saveBill(id: Long?, title: String, place: String, servicePercent: Int, payerId: Long?, participantIds: List<Long>): Long {
        val uid = requireUser()
        val old = id?.let { requireNotNull(ownBill(it)) { "Bill $it does not belong to the current user" } }
        val people = (participantIds + listOfNotNull(payerId)).distinct()
        require(dao.countOwnFriends(people, uid) == people.size) { "Participants must be friends of the current user" }
        val savedId = dao.saveBill(
            BillEntity(id ?: 0, uid, title, place, old?.createdAt ?: clock(), servicePercent, payerId, old?.deletedAt), participantIds
        )
        if (id == null) log(ActivityType.BILL_CREATED, savedId, "Создан счёт «$title»")
        else log(ActivityType.BILL_EDITED, savedId, "Изменён счёт «$title»")
        return savedId
    }

    /** Soft delete: the bill disappears from every screen but can be restored from the trash. */
    suspend fun moveBillToTrash(id: Long) {
        val bill = ownBill(id) ?: return
        dao.setDeletedAt(id, bill.ownerId, clock())
        log(ActivityType.BILL_TRASHED, id, "Счёт «${bill.title}» перемещён в корзину")
    }

    suspend fun restoreBill(id: Long) {
        val bill = ownBill(id) ?: return
        dao.setDeletedAt(id, bill.ownerId, null)
        log(ActivityType.BILL_RESTORED, id, "Счёт «${bill.title}» восстановлен из корзины")
    }

    /** Permanent delete: items, participants and repayments are removed by CASCADE. */
    suspend fun deleteBillForever(id: Long) {
        val bill = ownBill(id) ?: return
        dao.deleteBill(id, bill.ownerId)
        log(ActivityType.BILL_PURGED, id, "Счёт «${bill.title}» удалён навсегда")
    }

    suspend fun emptyTrash(): Int {
        val bills = dao.trashed(requireUser())
        bills.forEach { dao.deleteBill(it.id, it.ownerId) }
        if (bills.isNotEmpty()) log(ActivityType.BILL_PURGED, null, "Корзина очищена: удалено счетов — ${bills.size}")
        return bills.size
    }

    /**
     * Bills stay in the trash for [TRASH_DAYS] days. Called by TrashCleanupWorker and needs no session:
     * the term belongs to the bill itself, and the history entry goes to the owner of that bill.
     */
    suspend fun purgeOldTrash(): Int {
        val old = dao.expiredTrash(clock() - TRASH_DAYS * ActivityStats.DAY)
        old.forEach {
            dao.deleteBill(it.id, it.ownerId)
            log(ActivityType.BILL_PURGED, it.id, "Счёт «${it.title}» автоматически удалён из корзины", ownerId = it.ownerId)
        }
        return old.size
    }

    suspend fun setServicePercent(billId: Long, percent: Int) {
        val bill = ownBill(billId) ?: return
        if (bill.servicePercent == percent) return
        dao.setServicePercent(billId, bill.ownerId, percent)
        log(ActivityType.SERVICE_CHANGED, billId, "Сервис в «${bill.title}» изменён на $percent%")
    }

    // ---- Items ----

    suspend fun saveItem(billId: Long, itemId: Long?, title: String, price: Long, quantity: Int, sharedBy: Set<Long>, restored: Boolean = false) {
        val bill = ownBill(billId)?.title ?: return
        if (itemId != null && dao.itemExists(itemId, billId) == 0) return
        dao.saveItem(ItemEntity(itemId ?: 0, billId, title, price, quantity), sharedBy)
        val amount = price * quantity
        when {
            restored -> log(ActivityType.ITEM_RESTORED, billId, "Возвращена позиция «$title» в «$bill»", amount)
            itemId == null -> log(ActivityType.ITEM_ADDED, billId, "Добавлена позиция «$title» в «$bill»", amount)
            else -> log(ActivityType.ITEM_EDITED, billId, "Изменена позиция «$title» в «$bill»", amount)
        }
    }

    suspend fun deleteItem(billId: Long, item: BillItem) {
        val bill = ownBill(billId) ?: return
        dao.deleteItem(item.id, billId)
        log(ActivityType.ITEM_DELETED, billId, "Удалена позиция «${item.title}» из «${bill.title}»", item.amount)
    }

    // ---- Repayments ----

    suspend fun setRepaid(billId: Long, friendId: Long, repaid: Boolean, amount: Long) {
        val bill = ownBill(billId)?.title ?: return
        val name = dao.friend(friendId, requireUser())?.name ?: return
        if (repaid) {
            dao.insertRepayment(RepaymentEntity(billId, friendId))
            log(ActivityType.REPAID, billId, "$name вернул(а) долг за «$bill»", amount)
        } else {
            dao.deleteRepayment(billId, friendId)
            log(ActivityType.REPAYMENT_CANCELLED, billId, "Отменён возврат: $name, «$bill»", amount)
        }
    }

    suspend fun clearRepayments(billId: Long, returnedAmount: Long) {
        val bill = ownBill(billId) ?: return
        dao.clearRepayments(billId)
        log(ActivityType.REPAYMENT_CANCELLED, billId, "Сброшены все возвраты в «${bill.title}»", returnedAmount)
    }

    // ---- Friends ----

    /** Called when a session starts and when the profile name changes: "me" in the bills is always the account owner. */
    suspend fun saveSelf(uid: String, name: String) = dao.saveSelf(uid, name)

    suspend fun addFriend(name: String): Long {
        val id = dao.insertFriend(FriendEntity(ownerId = requireUser(), name = name))
        log(ActivityType.FRIEND_ADDED, null, "Добавлен друг $name")
        return id
    }

    suspend fun renameFriend(id: Long, name: String) {
        val friend = dao.friend(id, requireUser()) ?: return
        if (friend.isMe || friend.name == name) return // "me" is renamed in the profile
        dao.updateFriend(friend.copy(name = name))
        log(ActivityType.FRIEND_RENAMED, null, "${friend.name} переименован(а) в $name")
    }

    /** A friend can be deleted only if they are not "me" and not in any bill (including the trash), so no history is lost. */
    suspend fun deleteFriend(id: Long): Boolean {
        val friend = dao.friend(id, requireUser()) ?: return false
        if (friend.isMe || dao.billCountOf(id) > 0) return false
        dao.deleteFriend(id, friend.ownerId)
        log(ActivityType.FRIEND_DELETED, null, "Удалён друг ${friend.name}")
        return true
    }

    // ---- History ----

    suspend fun clearHistory() = dao.clearActivity(requireUser())

    // ---- Reminders ----

    /** Takes the uid explicitly: the background worker must work with the account it has started for. */
    suspend fun debtSummary(uid: String): DebtSummary = DebtSummary.of(dao.bills(uid).first().map { it.toBill() })

    companion object {
        const val TRASH_DAYS = 30
    }
}

private fun FriendEntity.toFriend() = Friend(id, name, isMe)

/** Database rows → domain model. */
private fun BillWithDetails.toBill() = Bill(
    id = bill.id,
    title = bill.title,
    place = bill.place,
    createdAt = bill.createdAt,
    servicePercent = bill.servicePercent,
    payer = payer?.toFriend(),
    participants = participants.map { it.toFriend() }.sortedWith(compareByDescending<Friend> { it.isMe }.thenBy { it.name.lowercase() }),
    items = items.sortedBy { it.item.id }.map { (item, shares) ->
        BillItem(item.id, item.title, item.price, item.quantity, shares.map { it.friendId }.toSet())
    },
    paidBack = repayments.map { it.friendId }.toSet(),
    deletedAt = bill.deletedAt
)
