package kz.example.splitbill

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kz.example.splitbill.notifications.DebtNotifier
import kz.example.splitbill.ui.AppViewModelProvider
import kz.example.splitbill.ui.SessionViewModel
import kz.example.splitbill.ui.navigation.SplitBillNavHost
import kz.example.splitbill.ui.theme.SplitBillTheme

class MainActivity : ComponentActivity() {
    private val session: SessionViewModel by viewModels { AppViewModelProvider.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After a rotation the same intent is delivered again, but the notification has already been handled.
        if (savedInstanceState == null) handle(intent)
        setContent {
            val authState by session.authState.collectAsStateWithLifecycle()
            val openBalancesOf by session.openBalancesOf.collectAsStateWithLifecycle()
            SplitBillTheme {
                Surface { SplitBillNavHost(authState, openBalancesOf, session::onBalancesOpened) }
            }
        }
    }

    /** The activity is already open (launchMode = singleTop) and the user taps a notification. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        intent.getStringExtra(DebtNotifier.EXTRA_OPEN_BALANCES_OF)?.let(session::onNotificationTap)
    }
}
