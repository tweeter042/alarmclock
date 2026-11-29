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

    /** A phone timer is up: shown with one short vibration (the phone rings it). */
    const val CHANNEL_PHONE_TIMERS = "wear_phone_timers"

    /** Tag of the phone-timer notifications (id = the phone's timer id). */
    const val TAG_PHONE_TIMER = "wear_phone_timer"

    /** The ring service's first notification, before it shows a ring (it must go foreground at once). */
    const val ID_RING_STARTING = 4100
    const val ID_SMART_WAKE = 4102
    const val ID_TIMERS = 4103
    const val ID_STOPWATCH = 4104
    const val ID_SNOOZED = 4105
    const val ID_NAP = 4106
    const val ID_TEST = 4107

    /** First id of the ring notifications ([ringId]); the range is theirs alone. */
    const val ID_RING_BASE = 5_000

    /**
     * The notification id of ring [seq]: a range of its own, so a ring never replaces (or, when it
     * ends, removes) the timer, stopwatch, snoozed, nap, smart-wake or test notification.
     */
    fun ringId(seq: Long): Int = ID_RING_BASE + (seq % 1_000).toInt()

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
            val phoneTimers = NotificationChannel(CHANNEL_PHONE_TIMERS, context.getString(R.string.wear_channel_phone_timers), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.wear_channel_phone_timers_description)
                // The phone rings its timer; the wrist feels one short buzz (posted once per ring).
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = PHONE_TIMER_VIBRATION
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannels(listOf(ring, status, smartWake, phoneTimers))
        }.onFailure { WatchLog.ring.w("Notification channels not created", it) }
    }

    /** One short buzz (off, on) for a phone timer that is up. */
    val PHONE_TIMER_VIBRATION = longArrayOf(0L, 600L)

    /** Opens the app on [route] (null = home). */
    fun openApp(context: Context, route: String?, requestCode: Int): PendingIntent {
        val intent = Intent(context, WearMainActivity::class.java)
            .apply { if (route != null) putExtra(WearMainActivity.EXTRA_ROUTE, route) }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
