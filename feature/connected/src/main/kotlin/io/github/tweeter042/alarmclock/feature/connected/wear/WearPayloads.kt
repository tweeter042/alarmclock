package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AlarmScheduleCalculator
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingSnoozed
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Repeat summary of an alarm in both watch languages. */
internal data class RepeatSummary(val en: String, val th: String)

/**
 * Phone → watch payloads (pure). The phone owns the schedule: every alarm carries its next
 * occurrence as the engine computes it, so the watch can ring on its own when the phone is away.
 */
internal object WearPayloads {

    fun alarm(alarm: Alarm, nextOccurrenceAt: Long?, summary: RepeatSummary): WearAlarm = WearAlarm(
        id = alarm.id,
        enabled = alarm.enabled,
        hour = alarm.time.hour,
        minute = alarm.time.minute,
        label = alarm.label,
        repeatSummaryEn = summary.en,
        repeatSummaryTh = summary.th,
        nextOccurrenceAt = if (alarm.enabled) nextOccurrenceAt else null,
        watchMode = alarm.watch.mode,
        watchSound = alarm.watch.watchSound,
        vibration = alarm.vibration.pattern,
        snoozeAllowed = snoozeAllowed(alarm, snoozeCount = 0),
        snoozeMinutes = SnoozePolicy.nextDurationMinutes(alarm.snooze, 0),
        ringDurationMinutes = alarm.dismiss.ringDurationMinutes,
        missions = alarm.missions.map { it.type },
        smartWake = alarm.smartWake.enabled && alarm.smartWake.source == SmartWakeSource.WATCH,
        smartWakeWindowMinutes = alarm.smartWake.windowMinutes,
    )

    /** Every saved alarm (sorted by time of day), with the next ring across all sources. */
    fun alarms(
        alarms: List<Alarm>,
        occurrences: Map<Long, Long?>,
        summaries: (Alarm) -> RepeatSummary,
        next: NextAlarm?,
        use24h: Boolean,
        language: String,
        now: Long,
    ): WearAlarmsPayload = WearAlarmsPayload(
        alarms = alarms
            .filter { it.id > 0L }
            .sortedWith(compareBy<Alarm>({ it.time.minuteOfDay }, { it.id }))
            .map { alarm(it, occurrences[it.id], summaries(it)) },
        next = next,
        use24h = use24h,
        language = if (language.startsWith("th")) "th" else "en",
        generatedAt = now,
    )

    fun ring(ring: ActiveRing): WearRingPayload = WearRingPayload(
        ringId = ring.ringId,
        alarmId = ring.sourceId,
        occurrenceAt = ring.occurrenceAt,
        kind = ring.kind,
        label = ring.alarm.label,
        startedAt = ring.startedAt,
        snoozeAllowed = ring.kind != RingKind.TIMER && snoozeAllowed(ring.alarm, ring.snoozeCount),
        snoozeMinutes = SnoozePolicy.nextDurationMinutes(ring.alarm.snooze, ring.snoozeCount),
        missions = ring.alarm.missions.map { it.type },
        vibration = ring.alarm.vibration.pattern,
        watchSound = ring.alarm.watch.watchSound,
    )

    fun snoozed(ringId: String, alarmId: Long, occurrenceAt: Long, until: Long) = WearRingSnoozed(ringId, alarmId, occurrenceAt, until)

    fun stopped(ringId: String, alarmId: Long, occurrenceAt: Long, outcome: RingOutcome) = WearRingStopped(ringId, alarmId, occurrenceAt, outcome)

    fun appearance(themeId: ThemeId, paletteId: String, dark: Boolean, colors: PaletteColors) =
        WearAppearancePayload(themeId = themeId, paletteId = paletteId, dark = dark, colors = colors)

    /** The watch may snooze when the phone would: enabled, under the limit, no missions required to snooze. */
    fun snoozeAllowed(alarm: Alarm, snoozeCount: Int): Boolean =
        SnoozePolicy.canSnooze(alarm.snooze, snoozeCount) && !SnoozePolicy.missionsRequiredToSnooze(alarm)

    /** The payload without its timestamp, to skip pushing an unchanged schedule. */
    fun fingerprint(payload: WearAlarmsPayload): WearAlarmsPayload = payload.copy(generatedAt = 0L)
}

/**
 * Next occurrence per alarm exactly as the engine plans it (core:alarm TriggerPlanner): the
 * schedule calculator with holidays and the alarm's group, skipping occurrences that were already
 * handled (rung, dismissed in advance, rung early by smart wake or the weather).
 */
internal object WearOccurrences {

    /** Handled occurrences: events with an outcome plus the ring the engine holds now. */
    fun handled(events: List<AlarmEvent>, active: ActiveRing?): Set<Pair<Long, Long>> = buildSet {
        events.filter { it.outcome != null && it.kind == RingKind.ALARM }.forEach { add(it.sourceId to it.occurrenceAt) }
        if (active != null && active.kind == RingKind.ALARM) add(active.sourceId to active.occurrenceAt)
    }

    fun next(
        alarm: Alarm,
        now: Long,
        zone: ZoneId,
        groups: List<AlarmGroup>,
        holidays: Set<LocalDate>,
        handled: Set<Pair<Long, Long>>,
    ): Long? {
        val groupEnabled = alarm.groupId?.let { id -> groups.firstOrNull { it.id == id }?.enabled } ?: true
        var after = Instant.ofEpochMilli(now).atZone(zone)
        repeat(MAX_HANDLED_SKIPS) {
            val next = AlarmScheduleCalculator.nextOccurrence(
                alarm = alarm,
                after = after,
                isHoliday = { it in holidays },
                groupEnabled = groupEnabled,
            ) ?: return null
            val millis = next.toInstant().toEpochMilli()
            if ((alarm.id to millis) !in handled) return millis
            after = next
        }
        return null
    }

    fun all(
        alarms: List<Alarm>,
        now: Long,
        zone: ZoneId,
        groups: List<AlarmGroup>,
        holidays: Set<LocalDate>,
        handled: Set<Pair<Long, Long>>,
    ): Map<Long, Long?> = alarms.associate { it.id to next(it, now, zone, groups, holidays, handled) }

    private const val MAX_HANDLED_SKIPS = 8
}
