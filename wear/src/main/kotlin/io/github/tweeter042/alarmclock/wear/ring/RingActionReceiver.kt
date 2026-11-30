package io.github.tweeter042.alarmclock.wear.ring

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Notification buttons: snooze / dismiss a ring, cancel the watch's own nap, Stop / +1 min on a
 * phone timer that is up (sent to the phone, which owns it); and the ring notification's delete
 * intent (swiped away while the ring sounds: posted again). Not exported.
 */
class RingActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val seq = intent.getLongExtra(EXTRA_SEQ, 0L)
        val graph = context.watchGraph()
        val engine = graph.engine
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(TIMEOUT_MILLIS) {
                    when (action) {
                        ACTION_SNOOZE -> engine.snooze(seq)
                        ACTION_DISMISS -> engine.dismiss(seq)
                        ACTION_RING_REMOVED -> engine.ringNotificationRemoved(seq)
                        ACTION_CANCEL_NAP -> engine.cancelLocalNap()
                        ACTION_PHONE_TIMER_STOP -> graph.commands.phoneTimer(seq, WearTimerAction.STOP)
                        ACTION_PHONE_TIMER_ADD_MINUTE -> graph.commands.phoneTimer(seq, WearTimerAction.ADD_MINUTE)
                    }
                }
            } catch (t: Throwable) {
                WatchLog.ring.e("Notification action failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "io.github.tweeter042.alarmclock.wear.action.SNOOZE"
        const val ACTION_DISMISS = "io.github.tweeter042.alarmclock.wear.action.DISMISS"
        const val ACTION_CANCEL_NAP = "io.github.tweeter042.alarmclock.wear.action.CANCEL_NAP"

        /** The ring notification's delete intent: swiped away, it comes back while the ring sounds. */
        const val ACTION_RING_REMOVED = "io.github.tweeter042.alarmclock.wear.action.RING_REMOVED"

        /** Stop / +1 min on a phone timer that is up (the extra is the phone's timer id). */
        const val ACTION_PHONE_TIMER_STOP = "io.github.tweeter042.alarmclock.wear.action.PHONE_TIMER_STOP"
        const val ACTION_PHONE_TIMER_ADD_MINUTE = "io.github.tweeter042.alarmclock.wear.action.PHONE_TIMER_ADD_MINUTE"
        private const val EXTRA_SEQ = "seq"
        private const val TIMEOUT_MILLIS = 8_000L

        /** [action] for ring [seq] (or, for the phone-timer actions, the phone's timer id). Unique per action and id. */
        fun pendingIntent(context: Context, action: String, seq: Long): PendingIntent {
            val intent = Intent(context, RingActionReceiver::class.java)
                .setAction(action)
                .setData("alarmclock-watch://ring/${action.substringAfterLast('.').lowercase()}/$seq".toUri())
                .putExtra(EXTRA_SEQ, seq)
            return PendingIntent.getBroadcast(context, (seq and 0xFFFF).toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
