package kz.example.splitbill.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.user
import kz.example.splitbill.ui.auth.LoginScreen
import kz.example.splitbill.ui.auth.RegisterScreen
import kz.example.splitbill.ui.auth.RequireAccount
import kz.example.splitbill.ui.balances.BalancesScreen
import kz.example.splitbill.ui.bill.BillDetailScreen
import kz.example.splitbill.ui.bill.SettleScreen
import kz.example.splitbill.ui.bills.BillsScreen
import kz.example.splitbill.ui.components.LoadingState
import kz.example.splitbill.ui.currency.CurrencyRatesScreen
import kz.example.splitbill.ui.editor.BillEditorScreen
import kz.example.splitbill.ui.editor.ItemEditorScreen
import kz.example.splitbill.ui.friends.FriendsScreen
import kz.example.splitbill.ui.history.HistoryScreen
import kz.example.splitbill.ui.profile.ProfileScreen
import kz.example.splitbill.ui.quick.QuickSplitScreen

private data class Tab(val route: Any, val label: String, val icon: ImageVector)

private val guestTabs = listOf(
    Tab(QuickSplitRoute, "Расчёт", Icons.Filled.Calculate),
    Tab(CurrencyRatesRoute(), "Валюты", Icons.Filled.CurrencyExchange),
    Tab(BillsRoute, "Счета", Icons.Filled.Receipt),
    Tab(ProfileRoute, "Профиль", Icons.Filled.Person)
)

private val userTabs = listOf(
    Tab(BillsRoute, "Счета", Icons.Filled.Receipt),
    Tab(FriendsRoute, "Друзья", Icons.Filled.Groups),
    Tab(BalancesRoute, "Балансы", Icons.Filled.AccountBalanceWallet),
    Tab(HistoryRoute, "История", Icons.Filled.History),
    Tab(ProfileRoute, "Профиль", Icons.Filled.Person)
)

private fun NavDestination?.isOn(tab: Tab) = this?.hierarchy?.any { it.hasRoute(tab.route::class) } == true

private fun NavController.openTab(route: Any) = navigate(route) {
    // Keep a single copy of each tab and remember its scroll/state when switching.
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/**
 * The role decides the tabs and the start screen. When it changes, NavHost receives a graph with another start
 * destination, and Navigation clears the whole back stack together with its ViewModels. So after signing out
 * neither the Back button nor a saved tab can bring back a screen of the previous user.
 *
 * [openBalancesOf] is the uid from a tapped notification.
 */
@Composable
fun SplitBillNavHost(
    authState: AuthState,
    openBalancesOf: String? = null,
    onBalancesOpened: () -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    // Until the saved session is restored we do not know the role, so neither guest nor private screens are shown.
    if (authState is AuthState.Loading) {
        LoadingState()
        return
    }
    val signedIn = authState is AuthState.Authenticated
    val tabs = if (signedIn) userTabs else guestTabs
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    // The bottom bar is visible only on the top-level screens.
    val showBottomBar = tabs.any(destination::isOn)

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = destination.isOn(tab),
                        onClick = { navController.openTab(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label, maxLines = 1) }
                    )
                }
            }
        }
    ) { padding ->
        // The graph is built once; destinations read the current role through this state.
        val currentAuth by rememberUpdatedState(authState)

        @Composable
        fun Protected(title: String, isTab: Boolean = false, content: @Composable () -> Unit) = RequireAccount(
            authState = currentAuth,
            title = title,
            onLogin = { navController.navigate(LoginRoute) },
            onRegister = { navController.navigate(RegisterRoute) },
            onBack = if (isTab) null else ({ navController.popBackStack() }),
            content = content
        )

        NavHost(
            navController = navController,
            startDestination = if (signedIn) BillsRoute else QuickSplitRoute,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding)
        ) {
            // ---- Everyone ----
            composable<QuickSplitRoute> {
                val guest = currentAuth is AuthState.Guest
                QuickSplitScreen(
                    onBack = if (guest) null else ({ navController.popBackStack() }),
                    onSave = if (guest) ({ navController.navigate(BillEditorRoute()) }) else null,
                    onConvert = { navController.navigate(CurrencyRatesRoute(it)) }
                )
            }
            composable<CurrencyRatesRoute> { entry ->
                // For a guest this is a tab, unless it was opened with an amount to convert.
                val isTab = currentAuth is AuthState.Guest && entry.toRoute<CurrencyRatesRoute>().amountKzt == 0L
                CurrencyRatesScreen(onBack = if (isTab) null else ({ navController.popBackStack() }))
            }
            composable<LoginRoute> {
                LoginScreen(
                    onBack = { navController.popBackStack() },
                    onRegister = { navController.navigate(RegisterRoute) { popUpTo<LoginRoute> { inclusive = true } } }
                )
            }
            composable<RegisterRoute> {
                RegisterScreen(
                    onBack = { navController.popBackStack() },
                    onLogin = { navController.navigate(LoginRoute) { popUpTo<RegisterRoute> { inclusive = true } } }
                )
            }

            // ---- Signed-in user ----
            composable<BillsRoute> {
                Protected("Счета", isTab = true) {
                    BillsScreen(
                        onBillClick = { navController.navigate(BillDetailRoute(it)) },
                        onNewBill = { navController.navigate(BillEditorRoute()) },
                        onOpenRates = { navController.navigate(CurrencyRatesRoute()) },
                        onQuickSplit = { navController.navigate(QuickSplitRoute) }
                    )
                }
            }
            composable<FriendsRoute> { Protected("Друзья", isTab = true) { FriendsScreen() } }
            composable<BalancesRoute> {
                Protected("Балансы", isTab = true) { BalancesScreen(onBillClick = { navController.navigate(SettleRoute(it)) }) }
            }
            composable<HistoryRoute> {
                Protected("История", isTab = true) { HistoryScreen(onOpenBill = { navController.navigate(BillDetailRoute(it)) }) }
            }
            composable<ProfileRoute> { Protected("Профиль", isTab = true) { ProfileScreen() } }
            composable<BillDetailRoute> {
                Protected("Счёт") {
                    BillDetailScreen(
                        onBack = { navController.popBackStack() },
                        onEdit = { billId -> navController.navigate(BillEditorRoute(billId)) },
                        onAddItem = { billId -> navController.navigate(ItemEditorRoute(billId)) },
                        onEditItem = { billId, itemId -> navController.navigate(ItemEditorRoute(billId, itemId)) },
                        onSettle = { billId -> navController.navigate(SettleRoute(billId)) },
                        onConvert = { amount -> navController.navigate(CurrencyRatesRoute(amount)) }
                    )
                }
            }
            composable<BillEditorRoute> {
                Protected("Новый счёт") {
                    BillEditorScreen(
                        onBack = { navController.popBackStack() },
                        onSaved = { billId, isNew ->
                            if (isNew) {
                                // Replace the editor with the new bill, so "back" returns to the list.
                                navController.navigate(BillDetailRoute(billId)) {
                                    popUpTo<BillEditorRoute> { inclusive = true }
                                }
                            } else {
                                navController.popBackStack()
                            }
                        }
                    )
                }
            }
            composable<ItemEditorRoute> { Protected("Позиция") { ItemEditorScreen(onDone = { navController.popBackStack() }) } }
            composable<SettleRoute> { Protected("Расчёт") { SettleScreen(onBack = { navController.popBackStack() }) } }
        }

        // After NavHost, so the graph already exists. A notification of another account is ignored.
        LaunchedEffect(openBalancesOf, authState) {
            if (openBalancesOf == null) return@LaunchedEffect
            if (openBalancesOf == authState.user?.uid) navController.openTab(BalancesRoute)
            onBalancesOpened()
        }
    }
}
