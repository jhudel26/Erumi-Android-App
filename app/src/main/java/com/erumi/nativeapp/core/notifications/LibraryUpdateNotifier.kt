package com.erumi.nativeapp.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.erumi.nativeapp.MainActivity
import com.erumi.nativeapp.core.download.DownloadHelper

object LibraryUpdateNotifier {
    const val CHANNEL_ID = "library_updates"
    const val GROUP_KEY = "com.erumi.nativeapp.LIBRARY_UPDATES"
    const val EXTRA_NAV_TYPE = "erumi_notif_nav_type"
    const val EXTRA_NAV_TARGET = "erumi_notif_nav_target"
    private const val SUMMARY_ID = 41000

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Library Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifications when anime or manhua in your library get new episodes or chapters."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun notifyUpdates(context: Context, updates: List<LibraryUpdateItem>) {
        if (updates.isEmpty()) return
        if (!DownloadHelper.areNotificationsEnabled(context)) return
        ensureChannel(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        updates.take(5).forEachIndexed { idx, item ->
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_NAV_TYPE, item.mediaType)
                putExtra(EXTRA_NAV_TARGET, item.navTarget)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                item.key.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(item.title)
                .setContentText(item.subtitle)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setGroup(GROUP_KEY)
                .setContentIntent(pendingIntent)
                .build()
            manager.notify(SUMMARY_ID + 1 + idx, notification)
        }

        if (updates.size > 1) {
            val summaryIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val summaryPi = PendingIntent.getActivity(
                context,
                SUMMARY_ID,
                summaryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val inbox = NotificationCompat.InboxStyle()
                .setBigContentTitle("${updates.size} library updates")
            updates.take(6).forEach { inbox.addLine("${it.title} — ${it.subtitle}") }
            val summary = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("${updates.size} titles updated")
                .setContentText(updates.joinToString(", ") { it.title })
                .setStyle(inbox)
                .setGroup(GROUP_KEY)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(summaryPi)
                .build()
            manager.notify(SUMMARY_ID, summary)
        }
    }
}
