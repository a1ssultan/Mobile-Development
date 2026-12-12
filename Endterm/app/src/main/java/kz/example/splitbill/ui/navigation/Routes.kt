package kz.example.splitbill.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe navigation: every destination is a @Serializable class, its fields are the arguments.

// ---- Open to everyone ----

/** One-time calculation; the start screen of a guest. */
@Serializable object QuickSplitRoute

/** Exchange rates and converter. amountKzt > 0 pre-fills the converter (e.g. with the total of a bill). */
@Serializable data class CurrencyRatesRoute(val amountKzt: Long = 0)

@Serializable object LoginRoute
@Serializable object RegisterRoute

// ---- Need an account ----

/** The start screen of a signed-in user. */
@Serializable object BillsRoute
@Serializable object FriendsRoute
@Serializable object BalancesRoute
@Serializable object HistoryRoute
@Serializable object ProfileRoute

@Serializable data class BillDetailRoute(val billId: Long)

/** billId = 0 creates a new bill. */
@Serializable data class BillEditorRoute(val billId: Long = 0)

/** itemId = 0 adds a new item. */
@Serializable data class ItemEditorRoute(val billId: Long, val itemId: Long = 0)

@Serializable data class SettleRoute(val billId: Long)
