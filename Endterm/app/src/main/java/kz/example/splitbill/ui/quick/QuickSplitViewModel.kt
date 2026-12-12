package kz.example.splitbill.ui.quick

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kz.example.splitbill.model.BillCalculator
import kz.example.splitbill.model.BillItem
import kz.example.splitbill.model.Friend
import kz.example.splitbill.model.Share
import kz.example.splitbill.util.tenge

/** [own] = what this person ordered only for themselves, as typed. */
data class QuickPerson(val id: Long, val name: String = "", val own: String = "") {
    val displayName: String get() = name.trim().ifEmpty { "Участник $id" }
}

data class QuickSplit(
    /** What everyone shares equally, as typed. */
    val common: String = "",
    val servicePercent: Int = 10,
    val people: List<QuickPerson> = listOf(QuickPerson(1), QuickPerson(2))
) {
    /** Empty until some amount is entered. Uses the same calculator as saved bills. */
    val shares: List<Share> by lazy {
        val items = listOf(BillItem(0, "Общее", common.toLongOrNull() ?: 0, 1)) +
            people.map { BillItem(it.id, it.displayName, it.own.toLongOrNull() ?: 0, 1, sharedBy = setOf(it.id)) }
        if (items.all { it.amount == 0L }) emptyList()
        else BillCalculator.calculate(people.map { Friend(it.id, it.displayName) }, items, servicePercent)
    }
    val total: Long get() = shares.sumOf { it.total }

    fun shareText(): String = buildString {
        appendLine("🧾 Счёт на ${tenge(total)}" + if (servicePercent > 0) " (сервис $servicePercent%)" else "")
        shares.forEach { appendLine("• ${it.person.name}: ${tenge(it.total)}") }
        append("Посчитано в SplitBill")
    }
}

/** One-time calculation, available to guests. Nothing is written to the database: the form lives only in this ViewModel. */
class QuickSplitViewModel : ViewModel() {
    private val _form = MutableStateFlow(QuickSplit())
    val form: StateFlow<QuickSplit> = _form.asStateFlow()

    fun onCommonChange(value: String) = _form.update { it.copy(common = digits(value)) }
    fun onServiceChange(percent: Int) = _form.update { it.copy(servicePercent = percent) }
    fun onNameChange(id: Long, value: String) = changePerson(id) { it.copy(name = value.take(30)) }
    fun onOwnChange(id: Long, value: String) = changePerson(id) { it.copy(own = digits(value)) }

    fun addPerson() = _form.update {
        if (it.people.size >= MAX_PEOPLE) it else it.copy(people = it.people + QuickPerson(it.people.maxOf { p -> p.id } + 1))
    }

    fun removePerson(id: Long) = _form.update {
        if (it.people.size <= MIN_PEOPLE) it else it.copy(people = it.people.filter { p -> p.id != id })
    }

    fun clear() { _form.value = QuickSplit() }

    private fun changePerson(id: Long, change: (QuickPerson) -> QuickPerson) =
        _form.update { form -> form.copy(people = form.people.map { if (it.id == id) change(it) else it }) }

    /** Whole tenge, at most 99 999 999, like the prices in saved bills. */
    private fun digits(value: String) = value.filter { it in '0'..'9' }.take(8)

    companion object {
        const val MIN_PEOPLE = 2
        const val MAX_PEOPLE = 20
    }
}
