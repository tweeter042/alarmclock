package io.github.tweeter042.alarmclock.wear.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives the watch's AlarmManager alarms (rings, snoozes, naps, timers, smart-wake windows).
 * Direct-Boot aware: it works after a reboot before the first unlock. Delivery of an exact alarm
 * also lets the app start its foreground ring service from the background.
 */
class WatchAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TRIGGER) return
        val typeName = intent.getStringExtra(EXTRA_TYPE) ?: return
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        val occurrenceAt = intent.getLongExtra(EXTRA_OCCURRENCE, 0L)
        val graph = context.watchGraph()
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(HANDLE_TIMEOUT_MILLIS) {
                    if (typeName == TYPE_KICK) {
                        graph.engine.kicked()
                    } else {
                        val type = runCatching { TriggerType.valueOf(typeName) }.getOrNull() ?: return@withTimeoutOrNull
                        graph.engine.triggerFired(type, id, occurrenceAt)
                    }
                } ?: WatchLog.schedule.w("Trigger $typeName timed out")
            } catch (t: Throwable) {
                WatchLog.schedule.e("Trigger $typeName failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TRIGGER = "io.github.tweeter042.alarmclock.wear.action.TRIGGER"
        const val EXTRA_TYPE = "type"
        const val EXTRA_ID = "id"
        const val EXTRA_OCCURRENCE = "occurrence"
        const val TYPE_KICK = "KICK"

        /** goAsync() allows about 10 s; the ring service takes over long before that. */
        private const val HANDLE_TIMEOUT_MILLIS = 8_000L
    }
}
