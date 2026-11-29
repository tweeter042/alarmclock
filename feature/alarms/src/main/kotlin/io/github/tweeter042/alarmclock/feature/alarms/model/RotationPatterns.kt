package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AlarmScheduleCalculator
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import java.time.LocalDate
import java.time.ZonedDateTime

/** Common shift-work cycles. `true` = a working day (the alarm rings). */
enum class RotationPreset(val pattern: List<Boolean>) {
    /** 4 on, 2 off (6-day cycle). */
    FOUR_ON_TWO_OFF(cycle(4, 2)),

    /** 2 on, 2 off (4-day cycle). */
    TWO_ON_TWO_OFF(cycle(2, 2)),

    /** 3 on, 3 off (6-day cycle). */
    THREE_ON_THREE_OFF(cycle(3, 3)),

    /** 5 on, 2 off (a working week that need not start on Monday). */
    FIVE_ON_TWO_OFF(cycle(5, 2)),

    /**
     * 2-2-3 ("Panama"): 2 on, 2 off, 3 on, 2 off, 2 on, 3 off (14-day cycle, every other weekend
     * free).
     */
    TWO_TWO_THREE(
        listOf(true, true, false, false, true, true, true, false, false, true, true, false, false, false),
    ),
    ;

    companion object {
        /** The preset whose pattern is exactly [pattern], if any. */
        fun of(pattern: List<Boolean>): RotationPreset? = entries.firstOrNull { it.pattern == pattern }
    }
}

private fun cycle(on: Int, off: Int): List<Boolean> = List(on) { true } + List(off) { false }

/** Pure helpers for editing a [RepeatRule.Rotation] (unit tested). */
object RotationPatterns {
    /** Shortest and longest cycle the editor offers (2 days … 6 weeks). */
    const val MIN_LENGTH = 2
    const val MAX_LENGTH = 42

    /** Flips day [index] of the cycle (out-of-range indices are ignored). */
    fun toggle(pattern: List<Boolean>, index: Int): List<Boolean> =
        if (index !in pattern.indices) pattern else pattern.mapIndexed { i, on -> if (i == index) !on else on }

    /** Changes the cycle length: longer cycles get days off appended, shorter ones are cut. */
    fun resize(pattern: List<Boolean>, length: Int): List<Boolean> {
        val n = length.coerceIn(MIN_LENGTH, MAX_LENGTH)
        return if (n <= pattern.size) pattern.take(n) else pattern + List(n - pattern.size) { false }
    }

    /** Working days / days off of one cycle. */
    fun onDays(pattern: List<Boolean>): Int = pattern.count { it }

    /** Day index of the cycle that [date] falls on (the anchor is day 0). */
    fun dayIndex(rule: RepeatRule.Rotation, date: LocalDate): Int? {
        if (rule.pattern.isEmpty()) return null
        val offset = java.time.temporal.ChronoUnit.DAYS.between(rule.anchorDate, date)
        return Math.floorMod(offset, rule.pattern.size.toLong()).toInt()
    }

    /**
     * The next [count] times an alarm at [time] with this rotation rings after [after]. With
     * [skipHolidays], days for which [isHoliday] is true are left out, like the engine does.
     */
    fun upcoming(
        rule: RepeatRule.Rotation,
        time: AlarmTime,
        after: ZonedDateTime,
        count: Int = 5,
        skipHolidays: Boolean = false,
        isHoliday: (LocalDate) -> Boolean = { false },
    ): List<ZonedDateTime> =
        AlarmScheduleCalculator.upcoming(Alarm(enabled = true, time = time, repeat = rule, skipHolidays = skipHolidays), after, count, isHoliday)
}
