package io.github.tweeter042.alarmclock.feature.widgets.model

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import java.time.Instant
import java.time.ZoneId

// =============================================================================================
// Next alarm (next-alarm widget, clock widget, next-alarm tile)
// =============================================================================================

/** What the "Skip" button of the next-alarm widget does for the alarm shown. */
enum class SkipAction {
    /** A repeating alarm: skip only this ring. */
    SKIP,
    /** A one-time alarm: switch it off (it would not ring again anyway). */
    TURN_OFF,
    /** Naps, calendar and location alarms, snoozes: nothing to skip from a widget. */
    NONE,
}

/** A skip the user set on an alarm that would otherwise ring before the alarm shown. */
data class SkippedRing(val alarmId: Long, val occurrenceAt: Long, val time: AlarmTime)

sealed interface NextAlarmDisplay {
    data object None : NextAlarmDisplay

    data class Upcoming(
        val kind: RingKind,
        val sourceId: Long,
        val triggerAt: Long,
        /** Wall-clock time of [triggerAt]. */
        val time: AlarmTime,
        val label: String,
        val skip: SkipAction,
        /** The ring is the end of a snooze. */
        val snoozed: Boolean,
        val skippedEarlier: SkippedRing?,
        val remainingMillis: Long,
    ) : NextAlarmDisplay
}

/** Pure mapping of the engine's next alarm and the alarms to what the widgets and tiles show. */
object NextAlarmMapper {

    fun map(next: NextAlarm?, alarms: List<Alarm>, activeRing: ActiveRing?, now: Long, zone: ZoneId): NextAlarmDisplay {
        if (next == null || next.triggerAt <= now - STALE_GRACE_MILLIS) return NextAlarmDisplay.None
        val local = Instant.ofEpochMilli(next.triggerAt).atZone(zone)
        val alarm = if (next.kind == RingKind.ALARM) alarms.firstOrNull { it.id == next.sourceId } else null
        val snoozed = activeRing != null && activeRing.state == RingState.SNOOZED &&
            activeRing.sourceId == next.sourceId && activeRing.snoozedUntil == next.triggerAt
        val skip = when {
            snoozed || alarm == null || !alarm.enabled -> SkipAction.NONE
            alarm.repeat.isRepeating -> SkipAction.SKIP
            else -> SkipAction.TURN_OFF
        }
        return NextAlarmDisplay.Upcoming(
            kind = next.kind,
            sourceId = next.sourceId,
            triggerAt = next.triggerAt,
            time = AlarmTime(local.hour, local.minute),
            label = next.label.ifBlank { alarm?.label.orEmpty() }.trim(),
            skip = skip,
            snoozed = snoozed,
            skippedEarlier = skippedBefore(alarms, next.triggerAt, now, zone),
            remainingMillis = (next.triggerAt - now).coerceAtLeast(0L),
        )
    }

    /** The earliest pending skip (of an enabled alarm) that falls before [before]. */
    fun skippedBefore(alarms: List<Alarm>, before: Long, now: Long, zone: ZoneId): SkippedRing? =
        alarms.asSequence()
            .filter { it.enabled }
            .mapNotNull { alarm -> alarm.skippedOccurrenceAt?.takeIf { it in (now + 1)..<before }?.let { alarm to it } }
            .minByOrNull { it.second }
            ?.let { (alarm, at) ->
                val local = Instant.ofEpochMilli(at).atZone(zone)
                SkippedRing(alarm.id, at, AlarmTime(local.hour, local.minute))
            }

    /** A trigger time a little in the past is still shown while the engine moves on to the next one. */
    private const val STALE_GRACE_MILLIS = 60_000L
}

// =============================================================================================
// Alarm switches widget
// =============================================================================================

data class AlarmToggleItem(
    val id: Long,
    val time: AlarmTime,
    val label: String,
    val repeat: RepeatRule,
    val enabled: Boolean,
    /** On, but its group is off: it will not ring. */
    val silencedByGroup: Boolean,
    /** A skip is pending for its next ring. */
    val skipPending: Boolean,
)

data class AlarmToggleList(val items: List<AlarmToggleItem>, val hiddenCount: Int) {
    val isEmpty: Boolean get() = items.isEmpty()
}

object AlarmToggleMapper {
    const val MAX_ITEMS = 6

    /** Alarms by time of day, then label, then age — the order of the alarm list. */
    private val order: Comparator<Alarm> = compareBy<Alarm>({ it.time.minuteOfDay }, { it.label.lowercase() }, { it.id })

    fun map(alarms: List<Alarm>, groups: List<AlarmGroup>, now: Long, max: Int = MAX_ITEMS): AlarmToggleList {
        val groupOn = groups.associate { it.id to it.enabled }
        val sorted = alarms.sortedWith(order)
        val items = sorted.take(max).map { alarm ->
            AlarmToggleItem(
                id = alarm.id,
                time = alarm.time,
                label = alarm.label.trim(),
                repeat = alarm.repeat,
                enabled = alarm.enabled,
                silencedByGroup = alarm.enabled && alarm.groupId?.let { groupOn[it] } == false,
                skipPending = alarm.enabled && (alarm.skippedOccurrenceAt ?: 0L) > now,
            )
        }
        return AlarmToggleList(items, hiddenCount = (sorted.size - items.size).coerceAtLeast(0))
    }
}

// =============================================================================================
// Nap widget and tile
// =============================================================================================

object NapOptions {
    /** Buttons of the nap widget, in minutes. */
    val WIDGET_MINUTES: List<Int> = listOf(10, 20, 30)

    /** The Quick Settings tile and the "Nap 20 min" shortcut. */
    const val QUICK_MINUTES: Int = 20

    /** When the pending nap rings, or null if no nap is set. */
    fun pendingNapAt(next: NextAlarm?, now: Long): Long? = next?.takeIf { it.kind == RingKind.NAP && it.triggerAt > now }?.triggerAt
}

// =============================================================================================
// Timer presets widget
// =============================================================================================

data class TimerWidgetState(
    /** Running, paused or ringing timers (at most [TimerWidgetMapper.MAX_ACTIVE]), ringing first. */
    val active: List<TimerModel>,
    val presets: List<TimerPreset>,
    val activeHidden: Int,
)

object TimerWidgetMapper {
    const val MAX_ACTIVE = 2
    const val MAX_PRESETS = 6

    fun map(timers: List<TimerModel>, presets: List<TimerPreset>): TimerWidgetState {
        val active = timers
            .filter { it.state != TimerState.IDLE }
            .sortedWith(compareBy<TimerModel>({ rank(it.state) }, { it.endAt ?: Long.MAX_VALUE }, { it.createdAt }, { it.id }))
        return TimerWidgetState(
            active = active.take(MAX_ACTIVE),
            presets = presets.sortedWith(compareBy<TimerPreset>({ it.sortOrder }, { it.id })).take(MAX_PRESETS),
            activeHidden = (active.size - MAX_ACTIVE).coerceAtLeast(0),
        )
    }

    private fun rank(state: TimerState): Int = when (state) {
        TimerState.RINGING -> 0
        TimerState.RUNNING -> 1
        TimerState.PAUSED -> 2
        TimerState.IDLE -> 3
    }

    /** Earliest end of a running timer (the widget refreshes then to show it ringing). */
    fun nextEnd(timers: List<TimerModel>, now: Long): Long? =
        timers.filter { it.state == TimerState.RUNNING }.mapNotNull { it.endAt }.filter { it > now }.minOrNull()
}
