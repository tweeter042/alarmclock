package io.github.tweeter042.alarmclock.wear.surfaces

import android.app.AlarmManager
import android.app.PendingIntent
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
 * A new day began (local midnight): the complication's "Tomorrow" is "Today" now, and the
 * complication is push-only, so the tile and the complication are refreshed ([Surfaces.refresh],
 * which schedules the next midnight again). Android sends no midnight broadcast an app can
 * receive (ACTION_DATE_CHANGED is not delivered to manifest receivers), hence an inexact
 * AlarmManager alarm (within [WINDOW_MILLIS] after midnight). Not exported.
 */
class DayChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DAY_CHANGED) return
        val graph = context.watchGraph()
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(TIMEOUT_MILLIS) { Surfaces.refresh(context, graph.store.current()) }
                    ?: WatchLog.tile.w("Midnight refresh timed out")
            } catch (t: Throwable) {
                WatchLog.tile.w("Midnight refresh failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DAY_CHANGED = "io.github.tweeter042.alarmclock.wear.action.DAY_CHANGED"

        /** The shortest window Android allows for an inexact alarm (API 31+): within 10 minutes. */
        const val WINDOW_MILLIS = 10 * 60_000L
        private const val REQUEST_CODE = 8_000_000
        private const val TIMEOUT_MILLIS = 8_000L

        /** (Re)schedules the refresh at [at] (one at a time: a later call replaces it). */
        fun schedule(context: Context, at: Long) {
            val app = context.applicationContext ?: context
            runCatching {
                val manager = app.getSystemService(AlarmManager::class.java) ?: return
                val operation = PendingIntent.getBroadcast(
                    app,
                    REQUEST_CODE,
                    Intent(app, DayChangeReceiver::class.java).setAction(ACTION_DAY_CHANGED),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                manager.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MILLIS, operation)
            }.onFailure { WatchLog.tile.w("Midnight refresh not scheduled", it) }
        }
    }
}
