package io.github.tweeter042.alarmclock.feature.sleep.home

import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.HOUR_MILLIS
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.MINUTE_MILLIS
import java.time.ZoneId

/** Tonight at a glance: when the user goes to bed, when the alarm rings and how much sleep fits in between. */
data class TonightPlan(
    /** Bedtime is switched on in the settings. */
    val bedtimeEnabled: Boolean,
    /** Tonight's bedtime (may already have passed), or null when there is none tonight. */
    val bedtimeAt: Long?,
    /** The morning alarm, if one rings within the next day. */
    val wakeAt: Long?,
    val wakeLabel: String?,
    /** Where the sleep opportunity is counted from: bedtime, or now once bedtime has passed. */
    val sleepFrom: Long,
    /** True when [sleepFrom] is "now" because bedtime already passed (or there is none). */
    val countedFromNow: Boolean,
    /** Minutes between [sleepFrom] and [wakeAt]; null without an alarm. */
    val opportunityMinutes: Int?,
    val goalMinutes: Int,
) {
    /** 0..1 share of the goal (for the ring chart). */
    val goalProgress: Float
        get() = opportunityMinutes?.let { (it.toFloat() / goalMinutes.coerceAtLeast(1)).coerceIn(0f, 1f) } ?: 0f

    /** Minutes missing to reach the goal (0 when it fits). */
    val shortfallMinutes: Int get() = opportunityMinutes?.let { (goalMinutes - it).coerceAtLeast(0) } ?: 0
}

/** Builds [TonightPlan] (pure; JVM tested). */
object TonightPlanner {
    /** A next alarm further away than this is not "tonight's" alarm. */
    private const val MAX_AHEAD_MILLIS = 24 * HOUR_MILLIS

    /** A bedtime this long ago still counts as tonight's (the night is in progress). */
    private const val NIGHT_IN_PROGRESS_MILLIS = 8 * HOUR_MILLIS

    fun plan(bedtime: BedtimeSettings, next: NextAlarm?, now: Long, zone: ZoneId): TonightPlan {
        val wakeAt = next?.takeIf { it.kind != RingKind.TIMER && it.triggerAt > now && it.triggerAt - now <= MAX_AHEAD_MILLIS }?.triggerAt
        val around = BedtimeSchedule.bedtimesAround(bedtime, now, zone, days = 2)
        val bedtimeAt = if (wakeAt != null) {
            // The bedtime of the night that ends with this alarm.
            around.lastOrNull { it < wakeAt && wakeAt - it <= MAX_AHEAD_MILLIS - 6 * HOUR_MILLIS }
        } else {
            around.lastOrNull { it <= now && now - it <= NIGHT_IN_PROGRESS_MILLIS } ?: around.firstOrNull { it > now && it - now <= MAX_AHEAD_MILLIS }
        }
        val fromNow = bedtimeAt == null || bedtimeAt <= now
        val sleepFrom = if (fromNow) now else bedtimeAt!!
        val opportunity = wakeAt?.let { ((it - sleepFrom).coerceAtLeast(0) / MINUTE_MILLIS).toInt() }
        return TonightPlan(
            bedtimeEnabled = bedtime.enabled && bedtime.days.isNotEmpty(),
            bedtimeAt = bedtimeAt,
            wakeAt = wakeAt,
            wakeLabel = if (wakeAt != null) next.label.takeIf { it.isNotBlank() } else null,
            sleepFrom = sleepFrom,
            countedFromNow = fromNow && bedtimeAt != null,
            opportunityMinutes = opportunity,
            goalMinutes = bedtime.sleepGoalMinutes.coerceIn(60, 16 * 60),
        )
    }
}

/** One night of sleep as read from Health Connect (possibly several sessions merged). */
data class NightSummary(
    val start: Long,
    val end: Long,
    val asleepMinutes: Int,
    /** Stages in time order (empty when the source records none). */
    val stages: List<SleepStageInfo>,
    /** Minutes per stage, largest first. */
    val stageMinutes: List<Pair<SleepStageType, Int>>,
    /** Data origin package of the longest session. */
    val source: String?,
)

/** Picks "last night" out of Health Connect sessions (pure; JVM tested). */
object LastNight {
    private const val WINDOW_MILLIS = 24 * HOUR_MILLIS
    private const val MERGE_GAP_MILLIS = 2 * HOUR_MILLIS

    /** Stages that are not sleep. */
    val AWAKE_STAGES = setOf(SleepStageType.AWAKE, SleepStageType.OUT_OF_BED)

    /** The read range for [pick]. */
    fun queryRange(now: Long): LongRange = (now - WINDOW_MILLIS - 12 * HOUR_MILLIS)..now

    /**
     * The main sleep that ended in the last 24 hours: sessions less than 2 h apart are one night
     * (a short wake-up splits some recordings); of several nights (a nap) the longest wins.
     */
    fun pick(sessions: List<SleepSessionInfo>, now: Long): NightSummary? {
        val recent = sessions.filter { it.end > it.start && it.end <= now + MINUTE_MILLIS && now - it.end <= WINDOW_MILLIS }.sortedBy { it.start }
        if (recent.isEmpty()) return null
        val groups = mutableListOf<MutableList<SleepSessionInfo>>()
        for (session in recent) {
            val last = groups.lastOrNull()
            if (last != null && session.start - last.maxOf { it.end } <= MERGE_GAP_MILLIS) last += session else groups += mutableListOf(session)
        }
        return groups.map(::summarize).maxByOrNull { it.asleepMinutes }
    }

    /** Asleep minutes of one session: its sleep stages, or its whole length when it has none. */
    fun asleepMinutes(session: SleepSessionInfo): Int {
        val millis = if (session.stages.isEmpty()) {
            session.end - session.start
        } else {
            session.stages.filter { it.stage !in AWAKE_STAGES && it.stage != SleepStageType.UNKNOWN }.sumOf { it.end - it.start }
                .takeIf { it > 0 } ?: (session.end - session.start - session.stages.filter { it.stage in AWAKE_STAGES }.sumOf { it.end - it.start })
        }
        return (millis.coerceAtLeast(0) / MINUTE_MILLIS).toInt()
    }

    private fun summarize(group: List<SleepSessionInfo>): NightSummary {
        val stages = group.flatMap { it.stages }.sortedBy { it.start }
        val perStage = stages.groupBy { it.stage }
            .mapValues { (_, list) -> (list.sumOf { it.end - it.start } / MINUTE_MILLIS).toInt() }
            .filterValues { it > 0 }
            .toList()
            .sortedByDescending { it.second }
        return NightSummary(
            start = group.minOf { it.start },
            end = group.maxOf { it.end },
            asleepMinutes = group.sumOf { asleepMinutes(it) },
            stages = stages,
            stageMinutes = perStage,
            source = group.maxByOrNull { it.end - it.start }?.source,
        )
    }
}
