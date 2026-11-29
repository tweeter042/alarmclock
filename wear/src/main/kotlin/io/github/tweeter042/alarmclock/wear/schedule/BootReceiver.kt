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
 * Re-registers every watch alarm after a reboot (also before the first unlock: LOCKED_BOOT_COMPLETED),
 * an app update and clock or time-zone changes. Rings that were going on when the watch went off
 * carry on, missed occurrences of the last minutes ring now.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ACTIONS) return
        val graph = context.watchGraph()
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(HANDLE_TIMEOUT_MILLIS) { graph.engine.systemEvent(action.substringAfterLast('.')) }
                    ?: WatchLog.schedule.w("Reschedule after $action timed out")
            } catch (t: Throwable) {
                WatchLog.schedule.e("Reschedule after $action failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
        const val HANDLE_TIMEOUT_MILLIS = 8_000L
    }
}
