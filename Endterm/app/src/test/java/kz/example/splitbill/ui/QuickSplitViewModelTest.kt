package kz.example.splitbill.ui

import kz.example.splitbill.ui.quick.QuickSplitViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickSplitViewModelTest {
    private val viewModel = QuickSplitViewModel()
    private val form get() = viewModel.form.value

    @Test fun splitsCommonAndPersonalAmountsWithService() {
        assertTrue(form.shares.isEmpty())
        viewModel.onCommonChange("6 000 ₸") // anything but digits is ignored
        viewModel.onOwnChange(2, "1000")
        assertEquals(listOf(3300L, 4400L), form.shares.map { it.total })
        assertEquals(7700L, form.total)
    }

    @Test fun peopleCanBeAddedAndRemovedButNotLessThanTwo() {
        viewModel.addPerson()
        viewModel.removePerson(1)
        viewModel.removePerson(2)
        assertEquals(listOf(2L, 3L), form.people.map { it.id })
        viewModel.onNameChange(3, " Дана ")
        assertEquals(listOf("Участник 2", "Дана"), form.people.map { it.displayName })
    }
}
