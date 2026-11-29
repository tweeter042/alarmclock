package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RepeatPresetsTest {

    @Test
    fun `modes are derived from stored rules`() {
        assertEquals(RepeatMode.ONCE, RepeatPresets.modeOf(RepeatRule.Once()))
        assertEquals(RepeatMode.ONCE, RepeatPresets.modeOf(RepeatRule.Once(LocalDate.of(2026, 12, 1))))
        assertEquals(RepeatMode.ONCE, RepeatPresets.modeOf(RepeatRule.Weekly(emptySet())))
        assertEquals(RepeatMode.EVERY_DAY, RepeatPresets.modeOf(RepeatRule.Weekly(IsoDays.ALL)))
        assertEquals(RepeatMode.WEEKDAYS, RepeatPresets.modeOf(RepeatRule.Weekly(IsoDays.WEEKDAYS)))
        assertEquals(RepeatMode.WEEKENDS, RepeatPresets.modeOf(RepeatRule.Weekly(IsoDays.WEEKEND)))
        assertEquals(RepeatMode.CUSTOM_DAYS, RepeatPresets.modeOf(RepeatRule.Weekly(setOf(1, 3, 5))))
        assertEquals(RepeatMode.SPECIFIC_DATES, RepeatPresets.modeOf(RepeatRule.SpecificDates(emptyList())))
        assertEquals(RepeatMode.SHIFT_ROTATION, RepeatPresets.modeOf(RepeatRule.Rotation(LocalDate.of(2026, 1, 1), listOf(true))))
    }

    @Test
    fun `invalid day numbers are ignored`() {
        assertEquals(RepeatMode.WEEKENDS, RepeatPresets.weeklyModeOf(setOf(6, 7, 9)))
        assertEquals(RepeatRule.Weekly(setOf(1)), RepeatPresets.normalize(RepeatRule.Weekly(setOf(1, 0, 8))))
        assertEquals(RepeatRule.Once(), RepeatPresets.normalize(RepeatRule.Weekly(setOf(0))))
    }

    @Test
    fun `date lists are de-duplicated and sorted`() {
        val a = LocalDate.of(2026, 12, 3)
        val b = LocalDate.of(2026, 12, 1)
        assertEquals(RepeatRule.SpecificDates(listOf(b, a)), RepeatPresets.normalize(RepeatRule.SpecificDates(listOf(a, b, a))))
        assertEquals(listOf(b, a), RepeatPresets.addDate(listOf(a), b))
        assertEquals(listOf(a), RepeatPresets.removeDate(listOf(a, b), b))
    }

    @Test
    fun `the next ring date is today until the time has passed`() {
        val morning = LocalDateTime.of(2026, 11, 28, 5, 0)
        val evening = LocalDateTime.of(2026, 11, 28, 23, 0)
        assertEquals(LocalDate.of(2026, 11, 28), RepeatPresets.nextRingDate(AlarmTime(6, 30), morning))
        assertEquals(LocalDate.of(2026, 11, 29), RepeatPresets.nextRingDate(AlarmTime(6, 30), evening))
        // Exactly now counts as passed.
        assertEquals(LocalDate.of(2026, 11, 29), RepeatPresets.nextRingDate(AlarmTime(23, 0), evening))
    }

    @Test
    fun `a past once date is not restored`() {
        val now = LocalDateTime.of(2026, 11, 28, 12, 0)
        val memory = RepeatMemory(onceDate = LocalDate.of(2026, 11, 20))
        assertEquals(RepeatRule.Once(), RepeatPresets.ruleFor(RepeatMode.ONCE, RepeatRule.Weekly(IsoDays.ALL), memory, AlarmTime(7, 0), now))
        val future = memory.copy(onceDate = LocalDate.of(2026, 12, 20))
        assertEquals(RepeatRule.Once(LocalDate.of(2026, 12, 20)), RepeatPresets.ruleFor(RepeatMode.ONCE, RepeatRule.Weekly(IsoDays.ALL), future, AlarmTime(7, 0), now))
    }
}

class RotationPatternsTest {

    private val zone = ZoneId.of("Asia/Bangkok")

    @Test
    fun `presets have the documented shapes`() {
        assertEquals(listOf(true, true, true, true, false, false), RotationPreset.FOUR_ON_TWO_OFF.pattern)
        assertEquals(listOf(true, true, false, false), RotationPreset.TWO_ON_TWO_OFF.pattern)
        assertEquals(listOf(true, true, true, false, false, false), RotationPreset.THREE_ON_THREE_OFF.pattern)
        assertEquals(listOf(true, true, true, true, true, false, false), RotationPreset.FIVE_ON_TWO_OFF.pattern)
        val panama = RotationPreset.TWO_TWO_THREE.pattern
        assertEquals(14, panama.size)
        assertEquals(7, panama.count { it })
        assertEquals(RotationPreset.TWO_TWO_THREE, RotationPreset.of(panama))
        assertNull(RotationPreset.of(listOf(true, false, true)))
    }

    @Test
    fun `toggle flips one day and ignores bad indices`() {
        val pattern = listOf(true, false, false)
        assertEquals(listOf(true, true, false), RotationPatterns.toggle(pattern, 1))
        assertEquals(pattern, RotationPatterns.toggle(pattern, 3))
        assertEquals(pattern, RotationPatterns.toggle(pattern, -1))
    }

    @Test
    fun `resize pads with days off, cuts, and stays within limits`() {
        val pattern = listOf(true, true, false)
        assertEquals(listOf(true, true, false, false, false), RotationPatterns.resize(pattern, 5))
        assertEquals(listOf(true, true), RotationPatterns.resize(pattern, 2))
        assertEquals(RotationPatterns.MIN_LENGTH, RotationPatterns.resize(pattern, 1).size)
        assertEquals(RotationPatterns.MAX_LENGTH, RotationPatterns.resize(pattern, 100).size)
    }

    @Test
    fun `day index wraps in both directions`() {
        val rule = RepeatRule.Rotation(LocalDate.of(2026, 11, 28), RotationPreset.FOUR_ON_TWO_OFF.pattern)
        assertEquals(0, RotationPatterns.dayIndex(rule, LocalDate.of(2026, 11, 28)))
        assertEquals(5, RotationPatterns.dayIndex(rule, LocalDate.of(2026, 12, 3)))
        assertEquals(0, RotationPatterns.dayIndex(rule, LocalDate.of(2026, 12, 4)))
        assertEquals(5, RotationPatterns.dayIndex(rule, LocalDate.of(2026, 11, 27)))
        assertNull(RotationPatterns.dayIndex(rule.copy(pattern = emptyList()), LocalDate.of(2026, 11, 28)))
    }

    @Test
    fun `the next five rings of 4 on 2 off`() {
        // Anchor Saturday 28 Nov: work Sat-Tue, off Wed-Thu, work again from Fri 4 Dec.
        val rule = RepeatRule.Rotation(LocalDate.of(2026, 11, 28), RotationPreset.FOUR_ON_TWO_OFF.pattern)
        val after = ZonedDateTime.of(2026, 11, 28, 23, 36, 0, 0, zone)
        val days = RotationPatterns.upcoming(rule, AlarmTime(6, 30), after).map { it.toLocalDate().dayOfMonth }
        assertEquals(listOf(29, 30, 1, 4, 5), days)
    }

    @Test
    fun `holidays are skipped when asked`() {
        val rule = RepeatRule.Rotation(LocalDate.of(2026, 11, 28), RotationPreset.FOUR_ON_TWO_OFF.pattern)
        val after = ZonedDateTime.of(2026, 11, 28, 23, 36, 0, 0, zone)
        val holiday = LocalDate.of(2026, 11, 30)
        val days = RotationPatterns.upcoming(rule, AlarmTime(6, 30), after, skipHolidays = true, isHoliday = { it == holiday })
            .map { it.toLocalDate().dayOfMonth }
        assertEquals(listOf(29, 1, 4, 5, 6), days)
    }

    @Test
    fun `a cycle without working days never rings`() {
        val rule = RepeatRule.Rotation(LocalDate.of(2026, 11, 28), listOf(false, false))
        val after = ZonedDateTime.of(2026, 11, 28, 23, 36, 0, 0, zone)
        assertEquals(emptyList<ZonedDateTime>(), RotationPatterns.upcoming(rule, AlarmTime(6, 30), after))
    }
}
