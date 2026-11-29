package io.github.tweeter042.alarmclock.feature.ringing.platform

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat

/**
 * Notification channels this module created in earlier versions and no longer uses. Deleting them
 * removes their leftover entries from the app's notification settings; deleting a channel that does
 * not exist does nothing.
 */
internal object ObsoleteChannels {

    /**
     * The anti-cheat "Back to the alarm" channel. The ring screen now comes back through the
     * engine's own ring notification (`AlarmEngine.reannounceRing`).
     */
    const val RING_RETURN = "ring_return"

    /** Cheap; never throws. */
    fun remove(context: Context) {
        try {
            NotificationManagerCompat.from(context).deleteNotificationChannel(RING_RETURN)
        } catch (t: Throwable) {
            Log.w(TAG, "An obsolete notification channel could not be removed", t)
        }
    }

    private const val TAG = "AlarmClock/Ring"
}
