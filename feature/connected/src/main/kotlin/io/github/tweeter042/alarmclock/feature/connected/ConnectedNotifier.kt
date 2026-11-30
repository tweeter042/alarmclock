package io.github.tweeter042.alarmclock.feature.connected

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/**
 * Notifications of :feature:connected (small icon `ds_ic_notification`, `conn_` channels):
 * the silent foreground notifications while SmartThings lights brighten before an alarm or dim
 * at bedtime, and "SmartThings did not work" notices (the alarm itself always rings; the user
 * just learns that the lights or scene failed).
 */
internal class ConnectedNotifier(private val context: Context) {

    // New entries go last: the notice ids follow the order (failureId).
    enum class Failure { SUNRISE_LIGHTS, SCENE, BEDTIME_LIGHTS }

    fun ensureChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_SUNRISE, context.getString(R.string.conn_channel_sunrise), NotificationManager.IMPORTANCE_LOW).apply {
                    description = context.getString(R.string.conn_channel_sunrise_description)
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                },
            )
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_SMART_HOME, context.getString(R.string.conn_channel_smart_home), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = context.getString(R.string.conn_channel_smart_home_description)
                    setShowBadge(false)
                },
            )
        }.onFailure { ConnLog.w(ConnLog.SUNRISE, "Notification channels not created", it) }
    }

    /** The foreground notification while lights brighten before [occurrenceAt]. */
    fun sunrise(occurrenceAt: Long, lights: Int, region: RegionSettings, stopIntent: PendingIntent): Notification {
        ensureChannels()
        val formatters = UiFormatters.from(context, region)
        val text = context.resources.getQuantityString(
            R.plurals.conn_sunrise_notification_text,
            lights,
            formatters.time.number(lights),
            formatters.time.time(occurrenceAt, ZoneId.systemDefault()),
        )
        return NotificationCompat.Builder(context, CHANNEL_SUNRISE)
            .setSmallIcon(DsR.drawable.ds_ic_notification)
            .setContentTitle(context.getString(R.string.conn_sunrise_notification_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp())
            .addAction(0, context.getString(R.string.conn_sunrise_notification_stop), stopIntent)
            .build()
    }

    /** The foreground notification while lights dim slowly at bedtime. */
    fun dimming(stopIntent: PendingIntent): Notification {
        ensureChannels()
        return NotificationCompat.Builder(context, CHANNEL_SUNRISE)
            .setSmallIcon(DsR.drawable.ds_ic_notification)
            .setContentTitle(context.getString(R.string.conn_dim_notification_title))
            .setContentText(context.getString(R.string.conn_dim_notification_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp())
            .addAction(0, context.getString(R.string.conn_sunrise_notification_stop), stopIntent)
            .build()
    }

    /**
     * Tells the user that the lights or a scene did not work (the alarm rings regardless). Tapping
     * it opens the SmartThings screen, where the connection can be checked and fixed.
     */
    fun showFailure(failure: Failure, error: Throwable) {
        ensureChannels()
        val reason = (error as? LocalizedError)?.let { context.getString(it.messageRes) } ?: context.getString(R.string.conn_st_error_network)
        val title = context.getString(
            when (failure) {
                Failure.SUNRISE_LIGHTS -> R.string.conn_failure_sunrise_title
                Failure.SCENE -> R.string.conn_failure_scene_title
                Failure.BEDTIME_LIGHTS -> R.string.conn_failure_bedtime_title
            },
        )
        // At bedtime no alarm has rung yet: say that alarms are not affected instead.
        val body = context.getString(if (failure == Failure.BEDTIME_LIGHTS) R.string.conn_failure_bedtime_body else R.string.conn_failure_body, reason)
        val notification = NotificationCompat.Builder(context, CHANNEL_SMART_HOME)
            .setSmallIcon(DsR.drawable.ds_ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(openSmartThings())
            .build()
        val manager = NotificationManagerCompat.from(context)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ConnLog.i(ConnLog.SUNRISE, "Notifications not allowed: failure notice skipped")
            return
        }
        try {
            manager.notify(failureId(failure), notification)
        } catch (e: SecurityException) {
            ConnLog.w(ConnLog.SUNRISE, "Failure notice not shown", e)
        }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN_APP,
        MainIntents.main(context).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    // Its own request code: PendingIntents that differ only in extras would otherwise be one.
    private fun openSmartThings(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN_SMARTTHINGS,
        MainIntents.openRoute(context, MainIntents.ROUTE_SMARTTHINGS).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CHANNEL_SUNRISE = "conn_sunrise"
        const val CHANNEL_SMART_HOME = "conn_smart_home"
        const val ID_SUNRISE = 0x5E01
        const val ID_DIMMING = 0x5E02
        private const val ID_FAILURE_BASE = 0x5E10
        private const val REQUEST_OPEN_APP = 0x5E20
        private const val REQUEST_OPEN_SMARTTHINGS = 0x5E21

        fun failureId(failure: Failure): Int = ID_FAILURE_BASE + failure.ordinal
    }
}
