package io.github.tweeter042.alarmclock.wear.surfaces

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.data.NextAlarms
import io.github.tweeter042.alarmclock.wear.data.WatchState
import java.time.Instant
import java.time.ZoneId

/**
 * Asks the system to refresh the tile and the complication when what they show changed (next
 * alarm, its switch, the nap, language, 12/24 h or palette — and the day: "Today" / "Tomorrow" are
 * relative to the local date, so the key holds the date and the time zone). The complication is
 * push-only, so a refresh is also due at the next local midnight even when nothing else changes
 * ([DayChangeReceiver], scheduled with every new key). Cheap to call on every change.
 */
object Surfaces {
    @Volatile private var lastKey: Any? = null

    fun refresh(context: Context, state: WatchState, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()) {
        val key = key(state, now, zone)
        if (key == lastKey) return
        lastKey = key
        val app = context.applicationContext ?: context
        runCatching { TileService.getUpdater(app).requestUpdate(NextAlarmTileService::class.java) }
            .onFailure { WatchLog.tile.w("Tile update request failed", it) }
        runCatching {
            ComplicationDataSourceUpdateRequester.create(app, ComponentName(app, NextAlarmComplicationService::class.java)).requestUpdateAll()
        }.onFailure { WatchLog.tile.w("Complication update request failed", it) }
        // The day label changes at midnight: come back then (a new day is a new key).
        DayChangeReceiver.schedule(app, nextDayStart(now, zone))
    }

    /** Everything the tile and the complication show depends on, at [now] in [zone]. */
    internal fun key(state: WatchState, now: Long, zone: ZoneId): List<Any?> {
        val subject = NextAlarms.tileSubject(state, now)
        return listOf(
            NextAlarms.nextAlarm(state, now)?.let { it.at to it.label },
            NextAlarms.next(state, now)?.let { it.at to it.kind },
            subject?.let { Triple(it.alarm.id, it.enabled, it.pending) },
            subject?.alarm?.let { it.hour * 60 + it.minute },
            state.nap?.until,
            state.alarms == null,
            state.language,
            state.use24h,
            state.appearance,
            // "Today" / "Tomorrow" and the times shown follow the local date and zone.
            Instant.ofEpochMilli(now).atZone(zone).toLocalDate(),
            zone.id,
        )
    }

    /** The start of the next local day after [now] (midnight; the first moment of the day where midnight is skipped). */
    fun nextDayStart(now: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
}
