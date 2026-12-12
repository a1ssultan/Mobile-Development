package kz.example.splitbill.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kz.example.splitbill.MainActivity
import kz.example.splitbill.R
import kz.example.splitbill.model.DebtSummary

interface DebtNotifications {
    /** False if the permission was denied, or notifications or the channel are turned off in the system settings. */
    fun canNotify(): Boolean
    fun show(uid: String, summary: DebtSummary)
    fun cancel()
}

class DebtNotifier(private val context: Context) : DebtNotifications {
    private val manager = NotificationManagerCompat.from(context)

    /** Creating an existing channel again does nothing, so this is safe to call on every start. */
    fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Напоминания о долгах", NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = "Раз в день, если есть невозвращённые долги"
        manager.createNotificationChannel(channel)
    }

    override fun canNotify(): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val channelOn = manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
        return permitted && channelOn && manager.areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission") // checked in canNotify()
    override fun show(uid: String, summary: DebtSummary) {
        if (!canNotify()) return
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Напоминание о долгах")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        // A locked screen shows only the title; the amounts are visible after unlocking.
        val publicVersion = builder.build()
        val notification = builder
            .setContentText(summary.shortText())
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary.shortText() + "\n" + summary.details()))
            .setContentIntent(openBalances(uid))
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()
        // The same id every time: a new reminder replaces the previous one.
        manager.notify(NOTIFICATION_ID, notification)
    }

    override fun cancel() = manager.cancel(NOTIFICATION_ID)

    /** A tap opens the Balances tab, but only if the same user is still signed in (checked in SplitBillNavHost). */
    private fun openBalances(uid: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_BALANCES_OF, uid)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val CHANNEL_ID = "debt_reminders"
        const val NOTIFICATION_ID = 1
        const val EXTRA_OPEN_BALANCES_OF = "open_balances_of"
    }
}
