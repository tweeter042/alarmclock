@file:UseSerializers(LocalDateSerializer::class)

package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.model.util.LocalDateSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.LocalDate
import java.time.LocalDateTime

/** The choices of the editor's Repeat section (one chip each). */
@Serializable
enum class RepeatMode {
    ONCE,
    EVERY_DAY,
    WEEKDAYS,
    WEEKENDS,
    CUSTOM_DAYS,
    SPECIFIC_DATES,
    SHIFT_ROTATION,
    ;

    /** Modes whose rule is [RepeatRule.Weekly]. */
    val isWeekly: Boolean get() = this == EVERY_DAY || this == WEEKDAYS || this == WEEKENDS || this == CUSTOM_DAYS
}

/**
 * What the user entered in repeat modes they have left, so switching modes back and forth never
 * loses input ("custom days" → "every day" → "custom days" brings the custom days back).
 */
@Serializable
data class RepeatMemory(
    val customDays: Set<Int> = emptySet(),
    val dates: List<LocalDate> = emptyList(),
    val rotation: RepeatRule.Rotation? = null,
    val onceDate: LocalDate? = null,
)

/** Pure helpers for repeat rules and their presets (unit tested). */
object RepeatPresets {

    /** The preset days of a weekly mode (null for [RepeatMode.CUSTOM_DAYS] and non-weekly modes). */
    fun presetDays(mode: RepeatMode): Set<Int>? = when (mode) {
        RepeatMode.EVERY_DAY -> IsoDays.ALL
        RepeatMode.WEEKDAYS -> IsoDays.WEEKDAYS
        RepeatMode.WEEKENDS -> IsoDays.WEEKEND
        else -> null
    }

    /** The weekly mode that shows exactly [days]: a preset when it matches one, otherwise custom days. */
    fun weeklyModeOf(days: Set<Int>): RepeatMode = when (days.filter { it in 1..7 }.toSet()) {
        IsoDays.ALL -> RepeatMode.EVERY_DAY
        IsoDays.WEEKDAYS -> RepeatMode.WEEKDAYS
        IsoDays.WEEKEND -> RepeatMode.WEEKENDS
        else -> RepeatMode.CUSTOM_DAYS
    }

    /** The mode a stored rule is shown in when the editor opens. */
    fun modeOf(rule: RepeatRule): RepeatMode = when (rule) {
        is RepeatRule.Once -> RepeatMode.ONCE
        is RepeatRule.Weekly -> if (rule.days.none { it in 1..7 }) RepeatMode.ONCE else weeklyModeOf(rule.days)
        is RepeatRule.SpecificDates -> RepeatMode.SPECIFIC_DATES
        is RepeatRule.Rotation -> RepeatMode.SHIFT_ROTATION
    }

    /**
     * A stored rule cleaned up for editing: a weekly rule without days rings once, so it is shown
     * (and saved) as [RepeatRule.Once]; invalid day numbers are dropped and dates de-duplicated.
     */
    fun normalize(rule: RepeatRule): RepeatRule = when (rule) {
        is RepeatRule.Once -> rule
        is RepeatRule.Weekly -> {
            val days = rule.days.filter { it in 1..7 }.toSet()
            if (days.isEmpty()) RepeatRule.Once() else RepeatRule.Weekly(days)
        }
        is RepeatRule.SpecificDates -> RepeatRule.SpecificDates(rule.dates.distinct().sorted())
        is RepeatRule.Rotation -> rule
    }

    /** Remembers what [rule] holds before the editor switches away from [mode]. */
    fun remember(memory: RepeatMemory, mode: RepeatMode, rule: RepeatRule): RepeatMemory = when {
        mode == RepeatMode.CUSTOM_DAYS && rule is RepeatRule.Weekly && rule.days.isNotEmpty() -> memory.copy(customDays = rule.days)
        mode == RepeatMode.SPECIFIC_DATES && rule is RepeatRule.SpecificDates && rule.dates.isNotEmpty() -> memory.copy(dates = rule.dates)
        mode == RepeatMode.SHIFT_ROTATION && rule is RepeatRule.Rotation -> memory.copy(rotation = rule)
        mode == RepeatMode.ONCE && rule is RepeatRule.Once -> memory.copy(onceDate = rule.date)
        else -> memory
    }

    /**
     * The rule for switching to [mode], given the current [rule], what was remembered and the
     * current time (for defaults such as "the next day this time comes up").
     */
    fun ruleFor(mode: RepeatMode, rule: RepeatRule, memory: RepeatMemory, time: AlarmTime, now: LocalDateTime): RepeatRule {
        val today = now.toLocalDate()
        return when (mode) {
            RepeatMode.ONCE -> RepeatRule.Once(memory.onceDate?.takeIf { !it.isBefore(today) })
            RepeatMode.EVERY_DAY, RepeatMode.WEEKDAYS, RepeatMode.WEEKENDS -> RepeatRule.Weekly(presetDays(mode)!!)
            RepeatMode.CUSTOM_DAYS -> {
                val current = (rule as? RepeatRule.Weekly)?.days.orEmpty()
                val days = memory.customDays.ifEmpty { current }.ifEmpty { setOf(nextRingDate(time, now).dayOfWeek.value) }
                RepeatRule.Weekly(days)
            }
            RepeatMode.SPECIFIC_DATES -> {
                val remembered = memory.dates.filter { !it.isBefore(today) }
                val fromOnce = (rule as? RepeatRule.Once)?.date?.takeIf { !it.isBefore(today) }
                val dates = remembered.ifEmpty { listOfNotNull(fromOnce) }.ifEmpty { listOf(nextRingDate(time, now)) }
                RepeatRule.SpecificDates(dates.distinct().sorted())
            }
            RepeatMode.SHIFT_ROTATION -> memory.rotation
                ?: RepeatRule.Rotation(anchorDate = today, pattern = RotationPreset.FOUR_ON_TWO_OFF.pattern)
        }
    }

    /** Today if [time] is still ahead of [now], otherwise tomorrow. */
    fun nextRingDate(time: AlarmTime, now: LocalDateTime): LocalDate =
        if (time.toLocalTime().isAfter(now.toLocalTime())) now.toLocalDate() else now.toLocalDate().plusDays(1)

    /** Adds [date] to a date list (sorted, without duplicates). */
    fun addDate(dates: List<LocalDate>, date: LocalDate): List<LocalDate> = (dates + date).distinct().sorted()

    /** Removes [date] from a date list. */
    fun removeDate(dates: List<LocalDate>, date: LocalDate): List<LocalDate> = dates.filter { it != date }
}
