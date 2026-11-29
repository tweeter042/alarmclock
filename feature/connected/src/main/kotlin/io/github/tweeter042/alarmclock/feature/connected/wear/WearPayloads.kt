package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AlarmScheduleCalculator
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.shared.wear.WearMission
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingSnoozed
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Repeat summary of an alarm in both watch languages. */
internal data class RepeatSummary(val en: String, val th: String)

/**
 * Phone → watch payloads (pure). The phone owns the schedule: every alarm carries its next
 * occurrences as the engine computes them (up to a week of them), its missions and what happens
 * when nobody answers, so the watch can keep ringing on its own while the phone is away.
 */
internal object WearPayloads {

    /**
     * [alarm] for the watch. [upcoming] are its next occurrences (holidays, groups, skips and
     * handled rings already applied, ascending); the first one is the next occurrence.
     */
    fun alarm(alarm: Alarm, upcoming: List<Long>, summary: RepeatSummary, now: Long): WearAlarm {
        val occurrences = if (alarm.enabled) upcoming else emptyList()
        return WearAlarm(
            id = alarm.id,
            enabled = alarm.enabled,
            hour = alarm.time.hour,
            minute = alarm.time.minute,
            label = alarm.label,
            repeatSummaryEn = summary.en,
            repeatSummaryTh = summary.th,
            nextOccurrenceAt = occurrences.firstOrNull(),
            watchMode = alarm.watch.mode,
            watchSound = alarm.watch.watchSound,
            vibration = alarm.vibration.pattern,
            snoozeAllowed = snoozeAllowed(alarm, snoozeCount = 0),
            snoozeMinutes = SnoozePolicy.nextDurationMinutes(alarm.snooze, 0),
            ringDurationMinutes = alarm.dismiss.ringDurationMinutes,
            missions = alarm.missions.map { it.type },
            smartWake = alarm.smartWake.enabled && alarm.smartWake.source == SmartWakeSource.WATCH,
            smartWakeWindowMinutes = alarm.smartWake.windowMinutes,
            upcomingOccurrences = WearAlarm.upcomingForWatch(occurrences, now),
            missionConfigs = missions(alarm, snoozeCount = 0),
            autoAction = alarm.dismiss.autoAction,
            snoozeEnabled = alarm.snooze.enabled,
            snoozeMaxCount = alarm.snooze.maxCount.coerceAtLeast(0),
            snoozeMode = alarm.snooze.mode,
            snoozeDecreaseStepMinutes = alarm.snooze.decreaseStepMinutes,
            snoozeMinDurationMinutes = alarm.snooze.minDurationMinutes,
        )
    }

    /** Every saved alarm (sorted by time of day), with the next ring across all sources. */
    fun alarms(
        alarms: List<Alarm>,
        occurrences: Map<Long, List<Long>>,
        summaries: (Alarm) -> RepeatSummary,
        next: NextAlarm?,
        use24h: Boolean,
        language: String,
        now: Long,
    ): WearAlarmsPayload = WearAlarmsPayload(
        alarms = alarms
            .filter { it.id > 0L }
            .sortedWith(compareBy<Alarm>({ it.time.minuteOfDay }, { it.id }))
            .map { alarm(it, occurrences[it.id].orEmpty(), summaries(it), now) },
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
        // A timer's "snooze" is +1 min (the engine restarts it for a minute), offered where the watch
        // rings it itself: WATCH_ONLY (otherwise the watch shows it under "On phone", with +1 min).
        snoozeAllowed = if (ring.kind == RingKind.TIMER) ring.alarm.watch.mode == WatchRingMode.WATCH_ONLY else snoozeAllowed(ring.alarm, ring.snoozeCount),
        snoozeMinutes = SnoozePolicy.nextDurationMinutes(ring.alarm.snooze, ring.snoozeCount),
        missions = ring.alarm.missions.map { it.type },
        vibration = ring.alarm.vibration.pattern,
        watchSound = ring.alarm.watch.watchSound,
        missionConfigs = missions(ring.alarm, ring.snoozeCount),
        snoozeCount = ring.snoozeCount,
        // Says the phone publishes its timers: the watch then shows a phone timer ringing under
        // "On phone" (one vibration) instead of ringing it too, unless it is WATCH_ONLY.
        watchMode = ring.alarm.watch.mode,
    )

    /**
     * The missions as the watch runs them, in order: type, difficulty (raised for [snoozeCount]
     * snoozes with SnoozeMode.HARDER_EACH_TIME, like the phone) and count. Every mission is listed,
     * also those only the phone can run (the watch then asks to finish on the phone); the
     * phone-only parts (registered codes, photos, stylus) stay on the phone.
     */
    fun missions(alarm: Alarm, snoozeCount: Int): List<WearMission> = alarm.missions.map { mission ->
        WearMission.of(mission.copy(difficulty = SnoozePolicy.effectiveDifficulty(alarm, mission, snoozeCount)))
    }

    /** "Test vibration on watch": a short buzz in the basic pattern, labelled [label]. */
    fun testVibration(label: String, now: Long) = WearTestVibration(label = label, vibration = VibrationPattern.BASIC, sentAt = now)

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
 * Occurrences per alarm exactly as the engine plans them (core:alarm TriggerPlanner): the schedule
 * calculator with holidays, the alarm's group and its skip-next, skipping occurrences that were
 * already handled (rung, rung early by smart wake or the weather, missed, or held by the engine
 * right now). A dismissal in advance is left to the alarm's skip (or switch-off): Unskip, or
 * switching the alarm on again, brings that occurrence back.
 */
internal object WearOccurrences {

    /**
     * Handled occurrences, like the engine: events that finished an occurrence (any outcome but a
     * dismissal in advance) plus every ring the engine holds.
     */
    fun handled(events: List<AlarmEvent>, rings: List<ActiveRing>): Set<Pair<Long, Long>> = buildSet {
        events.filter { it.kind == RingKind.ALARM && it.outcome != null && it.outcome != RingOutcome.DISMISSED_IN_ADVANCE }
            .forEach { add(it.sourceId to it.occurrenceAt) }
        rings.filter { it.kind == RingKind.ALARM }.forEach { add(it.sourceId to it.occurrenceAt) }
    }

    /** The next occurrence the engine rings (the first of [upcoming]). */
    fun next(
        alarm: Alarm,
        now: Long,
        zone: ZoneId,
        groups: List<AlarmGroup>,
        holidays: Set<LocalDate>,
        handled: Set<Pair<Long, Long>>,
    ): Long? = upcoming(alarm, now, zone, groups, holidays, handled, limit = 1).firstOrNull()

    /**
     * Up to [limit] occurrences of [alarm] after [now], ascending, in the order the engine would
     * ring them: each one is the engine's next occurrence once the previous one is over. A
     * one-time alarm has one (the engine switches it off after it rang); handled occurrences and
     * the skipped one (skip next) are left out.
     */
    fun upcoming(
        alarm: Alarm,
        now: Long,
        zone: ZoneId,
        groups: List<AlarmGroup>,
        holidays: Set<LocalDate>,
        handled: Set<Pair<Long, Long>>,
        limit: Int = WearAlarm.MAX_UPCOMING_OCCURRENCES,
    ): List<Long> {
        val groupEnabled = alarm.groupId?.let { id -> groups.firstOrNull { it.id == id }?.enabled } ?: true
        val result = ArrayList<Long>(limit.coerceAtLeast(0))
        var after = Instant.ofEpochMilli(now).atZone(zone)
        var skips = 0
        while (result.size < limit) {
            val next = AlarmScheduleCalculator.nextOccurrence(
                alarm = alarm,
                after = after,
                isHoliday = { it in holidays },
                groupEnabled = groupEnabled,
            ) ?: break
            val millis = next.toInstant().toEpochMilli()
            if ((alarm.id to millis) in handled) {
                if (++skips >= MAX_HANDLED_SKIPS) break
            } else {
                result += millis
                if (!alarm.repeat.isRepeating) break
            }
            after = next
        }
        return result
    }

    /** [upcoming] for every alarm (empty for alarms that do not ring). */
    fun all(
        alarms: List<Alarm>,
        now: Long,
        zone: ZoneId,
        groups: List<AlarmGroup>,
        holidays: Set<LocalDate>,
        handled: Set<Pair<Long, Long>>,
    ): Map<Long, List<Long>> = alarms.associate { it.id to upcoming(it, now, zone, groups, holidays, handled) }

    /** Like the engine (TriggerPlanner): give up after this many handled occurrences in a row. */
    private const val MAX_HANDLED_SKIPS = 16
}
