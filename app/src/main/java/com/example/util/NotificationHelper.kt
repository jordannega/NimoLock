package com.example.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_LOCKDOWN = "ironlock_active_channel"
    const val CHANNEL_ALERTS = "ironlock_alerts_channel"
    const val NOTIF_ID_LOCKDOWN = 4101
    const val NOTIF_ID_UNLOCKED = 4102

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val lockdownChannel = NotificationChannel(
            CHANNEL_LOCKDOWN,
            context.getString(R.string.notif_channel_lockdown_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_lockdown_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notif_channel_alerts_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_alerts_desc)
            enableVibration(true)
        }

        manager.createNotificationChannel(lockdownChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    fun buildLockdownNotification(
        context: Context,
        remainingMs: Long,
        appCount: Int,
        label: String,
    ): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val formatted = TimeFormatters.formatCountdown(remainingMs)
        return NotificationCompat.Builder(context, CHANNEL_LOCKDOWN)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$label · $formatted left")
            .setContentText("$appCount app${if (appCount == 1) "" else "s"} strictly sealed until timer ends")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun showUnlockedNotification(context: Context, label: String, durationMs: Long) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val openIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.notif_unlocked_title))
            .setContentText("You held strong through ${TimeFormatters.formatDurationCompact(durationMs)} ($label).")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()

        runCatching { manager.notify(NOTIF_ID_UNLOCKED, notification) }
    }
}
