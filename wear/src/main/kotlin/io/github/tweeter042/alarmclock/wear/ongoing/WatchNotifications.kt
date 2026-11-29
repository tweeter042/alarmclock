package io.github.tweeter042.alarmclock.wear.ongoing

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.ui.WearMainActivity

/** Notification channels and ids of the watch app (channel ids prefixed `wear_`). */
object WatchNotifications {
    const val CHANNEL_RING = "wear_ring"
    const val CHANNEL_STATUS = "wear_status"
    const val CHANNEL_SMART_WAKE = "wear_smart_wake"

    const val ID_RING = 4101
    const val ID_SMART_WAKE = 4102
    const val ID_TIMERS = 4103
    const val ID_STOPWATCH = 4104
    const val ID_SNOOZED = 4105
    const val ID_NAP = 4106

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            val ring = NotificationChannel(CHANNEL_RING, context.getString(R.string.wear_channel_ring), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.wear_channel_ring_description)
                // The ring service plays its own vibration and tone (USAGE_ALARM).
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            val status = NotificationChannel(CHANNEL_STATUS, context.getString(R.string.wear_channel_status), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.wear_channel_status_description)
                setSound(null, null)
                enableVibration(false)
            }
            val smartWake = NotificationChannel(CHANNEL_SMART_WAKE, context.getString(R.string.wear_channel_smart_wake), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.wear_channel_smart_wake_description)
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannels(listOf(ring, status, smartWake))
        }.onFailure { WatchLog.ring.w("Notification channels not created", it) }
    }

    /** Opens the app on [route] (null = home). */
    fun openApp(context: Context, route: String?, requestCode: Int): PendingIntent {
        val intent = Intent(context, WearMainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (route != null) putExtra(WearMainActivity.EXTRA_ROUTE, route) }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
