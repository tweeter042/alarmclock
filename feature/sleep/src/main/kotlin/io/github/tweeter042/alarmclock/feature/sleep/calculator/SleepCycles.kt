package io.github.tweeter042.alarmclock.feature.sleep.calculator

import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** One suggested time: wake up (or fall asleep) after [cycles] full sleep cycles. */
data class CycleSuggestion(
    val cycles: Int,
    /** Epoch millis of the suggested wake-up time (or bedtime). */
    val at: Long,
    /** Minutes of actual sleep (cycles × 90). */
    val sleepMinutes: Int,
    /** False for a bedtime that has already passed. */
    val available: Boolean = true,
    /** The suggestion closest to the user's sleep goal. */
    val recommended: Boolean = false,
)

/**
 * The 90-minute sleep cycle calculator (pure; JVM tested). Times are computed on the real
 * timeline, so "6 cycles" is always 9 hours of sleep, also across daylight-saving changes.
 */
object SleepCycles {
    const val CYCLE_MINUTES = 90
    const val DEFAULT_FALL_ASLEEP_MINUTES = 15

    /** Cycle counts suggested, fewest first (6–9 hours of sleep). */
    val CYCLE_COUNTS: List<Int> = listOf(4, 5, 6)

    /** Fall-asleep choices offered in the calculator. */
    val FALL_ASLEEP_OPTIONS: List<Int> = listOf(0, 5, 10, 15, 20, 30, 45)

    private const val MINUTE = 60_000L

    /**
     * "Sleep now": going to bed at [bedAt] and taking [fallAsleepMinutes] to fall asleep, the
     * wake-up times after 4, 5 and 6 cycles, earliest first. Rounded to the minute.
     */
    fun wakeTimes(bedAt: Long, fallAsleepMinutes: Int, goalMinutes: Int): List<CycleSuggestion> {
        val asleepAt = floorToMinute(bedAt) + fallAsleepMinutes.coerceIn(0, 120) * MINUTE
        return markRecommended(
            CYCLE_COUNTS.map { n -> CycleSuggestion(n, asleepAt + n * CYCLE_MINUTES * MINUTE, n * CYCLE_MINUTES) },
            goalMinutes,
        )
    }

    /**
     * "Wake up at…": the times to go to bed so that 6, 5 or 4 cycles (plus the time to fall
     * asleep) end at [wakeAt], earliest first. Bedtimes before [now] are marked unavailable.
     */
    fun bedtimes(wakeAt: Long, fallAsleepMinutes: Int, now: Long, goalMinutes: Int): List<CycleSuggestion> {
        val fall = fallAsleepMinutes.coerceIn(0, 120) * MINUTE
        val suggestions = CYCLE_COUNTS.sortedDescending().map { n ->
            val at = wakeAt - n * CYCLE_MINUTES * MINUTE - fall
            CycleSuggestion(n, at, n * CYCLE_MINUTES, available = at >= floorToMinute(now))
        }
        return markRecommended(suggestions, goalMinutes)
    }

    /** The next time [time] occurs after [now] (today or tomorrow), DST gaps resolved forward. */
    fun nextOccurrence(time: AlarmTime, now: Long, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val todayAt = ZonedDateTime.of(today, time.toLocalTime(), zone).toInstant().toEpochMilli()
        return if (todayAt > now) todayAt else ZonedDateTime.of(today.plusDays(1), time.toLocalTime(), zone).toInstant().toEpochMilli()
    }

    /** Wall-clock time of [epochMillis] (for prefilling a new alarm). */
    fun timeOf(epochMillis: Long, zone: ZoneId): AlarmTime = AlarmTime.of(Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime())

    /** The available suggestion closest to the goal is recommended (ties: more sleep). */
    private fun markRecommended(suggestions: List<CycleSuggestion>, goalMinutes: Int): List<CycleSuggestion> {
        val best = suggestions.filter { it.available }
            .minWithOrNull(compareBy<CycleSuggestion> { abs(it.sleepMinutes - goalMinutes) }.thenByDescending { it.sleepMinutes })
        return suggestions.map { it.copy(recommended = it == best) }
    }

    private fun floorToMinute(millis: Long): Long = millis - Math.floorMod(millis, MINUTE)
}
