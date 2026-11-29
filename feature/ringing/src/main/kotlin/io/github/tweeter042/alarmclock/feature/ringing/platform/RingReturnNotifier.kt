package io.github.tweeter042.alarmclock.feature.ringing.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.feature.ringing.R
import io.github.tweeter042.alarmclock.feature.ringing.RingScreens
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/**
 * Anti-cheat: brings the ring screen back after the user left it while an anti-cheat alarm rings.
 *
 * Android does not let a background app start an activity, but a notification with a full-screen
 * intent may: while the phone is locked (or the screen is off) the system opens the ring screen
 * at once; while the phone is in use it shows a heads-up "Your alarm is still ringing" instead.
 * Each [show] posts under a new id, which is what makes the system fire the full-screen intent
 * again (e.g. every time the screen turns back on).
 */
internal class RingReturnNotifier(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)
    private var generation = 0
    private var shownId: Int? = null

    fun show(ringId: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Notifications are off: the ring screen cannot be brought back")
            return
        }
        ensureChannel()
        generation++
        val id = Math.floorMod(ringId.hashCode() * 31 + generation, ID_RANGE)
        val previous = shownId
        try {
            manager.notify(NOTIFICATION_TAG, id, build(ringId))
            shownId = id
        } catch (e: SecurityException) {
            Log.w(TAG, "Return notification not allowed", e)
        } catch (t: Throwable) {
            Log.e(TAG, "Return notification failed", t)
        }
        if (previous != null && previous != id) cancel(previous)
    }

    fun cancel() {
        shownId?.let(::cancel)
        shownId = null
    }

    private fun cancel(id: Int) {
        try {
            manager.cancel(NOTIFICATION_TAG, id)
        } catch (t: Throwable) {
            Log.w(TAG, "Return notification could not be removed", t)
        }
    }

    private fun build(ringId: String): Notification {
        val intent = RingScreens.ringIntent(context, ringId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val screen = PendingIntent.getActivity(context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(DsR.drawable.ds_ic_notification)
            .setContentTitle(context.getString(R.string.ring_return_title))
            .setContentText(context.getString(R.string.ring_return_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setLocalOnly(true)
            .setShowWhen(false)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .build()
    }

    /**
     * IMPORTANCE_HIGH (full-screen intents need it) without sound or vibration: the alarm is
     * already sounding. Created every time: for an existing channel this only refreshes its name
     * and description in the current language.
     */
    private fun ensureChannel() {
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.ring_channel_return_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.ring_channel_return_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            system.createNotificationChannel(channel)
        } catch (t: Throwable) {
            Log.e(TAG, "Return channel could not be created", t)
        }
    }

    companion object {
        const val CHANNEL_ID = "ring_return"
        const val NOTIFICATION_TAG = "ring_return"
        private const val ID_RANGE = 1_000

        /** Outside the engine's request-code blocks (1–31 in the top bits). */
        private const val REQUEST_CODE = 0x0052_4E47
        private const val TAG = "AlarmClock/Ring"
    }
}
