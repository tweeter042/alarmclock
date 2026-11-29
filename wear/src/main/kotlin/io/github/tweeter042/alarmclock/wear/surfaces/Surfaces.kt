package io.github.tweeter042.alarmclock.wear.surfaces

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.data.NextAlarms
import io.github.tweeter042.alarmclock.wear.data.WatchState

/**
 * Asks the system to refresh the tile and the complication when what they show changed
 * (next alarm, its switch, the nap, language, 12/24 h or palette). Cheap to call on every change.
 */
object Surfaces {
    @Volatile private var lastKey: Any? = null

    fun refresh(context: Context, state: WatchState) {
        val now = System.currentTimeMillis()
        val subject = NextAlarms.tileSubject(state, now)
        val key = listOf(
            NextAlarms.nextAlarm(state, now)?.let { it.at to it.label },
            NextAlarms.next(state, now)?.let { it.at to it.kind },
            subject?.let { Triple(it.alarm.id, it.enabled, it.pending) },
            subject?.alarm?.let { it.hour * 60 + it.minute },
            state.nap?.until,
            state.alarms == null,
            state.language,
            state.use24h,
            state.appearance,
        )
        if (key == lastKey) return
        lastKey = key
        val app = context.applicationContext ?: context
        runCatching { TileService.getUpdater(app).requestUpdate(NextAlarmTileService::class.java) }
            .onFailure { WatchLog.tile.w("Tile update request failed", it) }
        runCatching {
            ComplicationDataSourceUpdateRequester.create(app, ComponentName(app, NextAlarmComplicationService::class.java)).requestUpdateAll()
        }.onFailure { WatchLog.tile.w("Complication update request failed", it) }
    }
}
