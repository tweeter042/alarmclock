package io.github.tweeter042.alarmclock.feature.settings.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** Tells the user when automatic backups keep failing (folder gone, permission revoked, …). */
internal object BackupNotifier {
    const val CHANNEL_ID = "settings_backup"
    private const val NOTIFICATION_ID = 0x5E77_0001

    fun showFailed(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        try {
            ensureChannel(context)
            val open = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                MainIntents.openRoute(context, MainIntents.ROUTE_SETTINGS),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(DsR.drawable.ds_ic_notification)
                .setContentTitle(context.getString(R.string.settings_backup_failed_notification_title))
                .setContentText(context.getString(R.string.settings_backup_failed_notification_text))
                .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.settings_backup_failed_notification_text)))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w("AlarmClock/Backup", "Backup failure notification not allowed")
        }
    }

    /** Creates the channel, or renames it in the current language (importance is kept). */
    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.settings_backup_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.settings_backup_channel_description)
            },
        )
    }
}
