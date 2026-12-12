package kz.example.splitbill.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import kz.example.splitbill.SplitBillApp
import kz.example.splitbill.ui.auth.AuthViewModel
import kz.example.splitbill.ui.balances.BalancesViewModel
import kz.example.splitbill.ui.bill.BillDetailViewModel
import kz.example.splitbill.ui.bills.BillsViewModel
import kz.example.splitbill.ui.currency.CurrencyViewModel
import kz.example.splitbill.ui.editor.BillEditorViewModel
import kz.example.splitbill.ui.editor.ItemEditorViewModel
import kz.example.splitbill.ui.friends.FriendsViewModel
import kz.example.splitbill.ui.history.HistoryViewModel
import kz.example.splitbill.ui.navigation.CurrencyRatesRoute
import kz.example.splitbill.ui.profile.ProfileViewModel
import kz.example.splitbill.ui.quick.QuickSplitViewModel

/**
 * Creates every ViewModel with its dependencies.
 * createSavedStateHandle() gives the ViewModel the navigation arguments of its screen (e.g. billId).
 */
object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer { SessionViewModel(container().authRepository) }
        initializer { AuthViewModel(container().authRepository) }
        initializer { ProfileViewModel(container().authRepository, container().profileRepository, container().reminderSettings, container().scheduler) }
        initializer { QuickSplitViewModel() }
        initializer { BillsViewModel(repository()) }
        initializer { BillDetailViewModel(createSavedStateHandle(), repository()) }
        initializer { BillEditorViewModel(createSavedStateHandle(), repository()) }
        initializer { ItemEditorViewModel(createSavedStateHandle(), repository()) }
        initializer { FriendsViewModel(repository()) }
        initializer { BalancesViewModel(repository()) }
        initializer { HistoryViewModel(repository()) }
        initializer { CurrencyViewModel(container().currencyRepository, createSavedStateHandle().toRoute<CurrencyRatesRoute>().amountKzt) }
    }

    private fun CreationExtras.container() = (this[APPLICATION_KEY] as SplitBillApp).container
    private fun CreationExtras.repository() = container().repository
}
