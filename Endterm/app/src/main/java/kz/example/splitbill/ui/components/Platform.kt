package kz.example.splitbill.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kz.example.splitbill.SplitBillApp

// Parts of the UI that talk to the Android system: share sheet and notification permission.

/** Implicit intent: Android shows the share sheet (WhatsApp, Telegram, ...). */
fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, "Отправить расчёт"))
}

class NotificationAccess(val granted: Boolean, val request: () -> Unit)

/**
 * Notification permission as Compose state.
 * request() shows the system dialog (Android 13+). If the dialog can no longer be shown, because the user
 * has denied it for good or turned notifications off in the settings, it opens the settings of the app.
 */
@Composable
fun rememberNotificationAccess(onGranted: () -> Unit = {}, onDenied: () -> Unit = {}): NotificationAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val notifier = (context.applicationContext as SplitBillApp).container.notifier
    var granted by remember { mutableStateOf(notifier.canNotify()) }
    var rationaleBefore by remember { mutableStateOf(false) }

    // The user may change the permission in the system settings and come back.
    LifecycleResumeEffect(Unit) {
        granted = notifier.canNotify()
        onPauseOrDispose { }
    }

    fun openSettings() = context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    )

    fun canAskAgain() = activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = notifier.canNotify()
        when {
            granted -> onGranted()
            // Permission is there but notifications are off, or Android refused without showing the dialog.
            allowed || (!rationaleBefore && !canAskAgain()) -> openSettings()
            else -> onDenied()
        }
    }
    return NotificationAccess(granted) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            rationaleBefore = canAskAgain()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else openSettings()
    }
}
