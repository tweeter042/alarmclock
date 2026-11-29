package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AwakeCheckConfig
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingConfig
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class NapOptionsTest {
    @Test
    fun `presets are the quick nap lengths`() {
        assertEquals(listOf(5, 10, 15, 20, 30, 45, 60), NapOptions.PRESETS)
        assertTrue(NapOptions.PRESETS.all(NapOptions::isValid))
    }

    @Test
    fun `custom naps are 1 minute to 12 hours`() {
        assertFalse(NapOptions.isValid(0))
        assertTrue(NapOptions.isValid(1))
        assertTrue(NapOptions.isValid(720))
        assertFalse(NapOptions.isValid(721))
        assertEquals(25, NapOptions.minutesOf(25 * 60_000L + 59_000L))
        assertEquals(0, NapOptions.minutesOf(-5))
    }

    @Test
    fun `ring time is now plus the nap`() {
        assertEquals(1_000L + 20 * 60_000L, NapOptions.ringsAt(1_000L, 20))
        assertEquals(NapOptions.MAX_MINUTES * 60_000L, NapOptions.ringsAt(0L, 10_000))
    }
}

class NewAlarmDefaultsTest {
    @Test
    fun `next round half hour is strictly after now`() {
        assertEquals(AlarmTime(7, 30), NewAlarmDefaults.nextRoundHalfHour(LocalTime.of(7, 10)))
        assertEquals(AlarmTime(8, 0), NewAlarmDefaults.nextRoundHalfHour(LocalTime.of(7, 30)))
        assertEquals(AlarmTime(8, 0), NewAlarmDefaults.nextRoundHalfHour(LocalTime.of(7, 59, 59)))
        assertEquals(AlarmTime(0, 0), NewAlarmDefaults.nextRoundHalfHour(LocalTime.of(23, 36)))
        assertEquals(AlarmTime(0, 30), NewAlarmDefaults.nextRoundHalfHour(LocalTime.MIDNIGHT))
    }

    @Test
    fun `preset times must be complete and valid`() {
        assertEquals(AlarmTime(6, 15), NewAlarmDefaults.presetTime(6, 15))
        assertNull(NewAlarmDefaults.presetTime(-1, -1))
        assertNull(NewAlarmDefaults.presetTime(6, -1))
        assertNull(NewAlarmDefaults.presetTime(24, 0))
    }

    @Test
    fun `new alarms take the defaults but reset identity`() {
        val defaults = Alarm(
            id = 9,
            enabled = false,
            label = "ignored",
            time = AlarmTime(1, 1),
            repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS),
            skippedOccurrenceAt = 5L,
            createdAt = 1L,
            updatedAt = 2L,
            smartWake = SmartWakeConfig(enabled = true),
        )
        val alarm = NewAlarmDefaults.newAlarm(defaults, AlarmTime(6, 45), LocalTime.of(22, 0))
        assertEquals(0L, alarm.id)
        assertTrue(alarm.enabled)
        assertEquals("", alarm.label)
        assertEquals(AlarmTime(6, 45), alarm.time)
        assertEquals(RepeatRule.Weekly(IsoDays.WEEKDAYS), alarm.repeat)
        assertNull(alarm.skippedOccurrenceAt)
        assertEquals(0L, alarm.createdAt)
        assertTrue(alarm.smartWake.enabled)
        assertEquals(AlarmTime(22, 30), NewAlarmDefaults.newAlarm(defaults, null, LocalTime.of(22, 0)).time)
    }

    @Test
    fun `a new alarm never deletes itself after use`() {
        val template = Alarm(deleteAfterDismiss = true)
        assertFalse(NewAlarmDefaults.newAlarm(template, AlarmTime(6, 0), LocalTime.NOON).deleteAfterDismiss)
    }

    @Test
    fun `stale dates in the defaults are dropped`() {
        val once = Alarm(repeat = RepeatRule.Once(LocalDate.of(2020, 1, 1)))
        assertEquals(RepeatRule.Once(), NewAlarmDefaults.newAlarm(once, null, LocalTime.NOON).repeat)
        val dates = Alarm(repeat = RepeatRule.SpecificDates(listOf(LocalDate.of(2020, 1, 1))))
        assertEquals(RepeatRule.Once(), NewAlarmDefaults.newAlarm(dates, null, LocalTime.NOON).repeat)
    }
}

class AlarmRulesTest {
    @Test
    fun `normalize keeps everything in range`() {
        val alarm = AlarmRules.normalize(
            Alarm(
                label = "y".repeat(80),
                dismiss = DismissConfig(ringDurationMinutes = 0, missionIdleTimeoutSeconds = 1),
                awakeCheck = AwakeCheckConfig(delayMinutes = 99, responseSeconds = 100),
                smartWake = SmartWakeConfig(windowMinutes = 5, source = SmartWakeSource.PHONE),
                briefing = BriefingConfig(speechRatePercent = 400),
                weatherAdjust = WeatherAdjustConfig(minutesEarlier = 0, conditions = setOf(WeatherCondition.UNKNOWN, WeatherCondition.RAIN)),
            ),
        )
        assertEquals(AlarmRules.LABEL_MAX_LENGTH, alarm.label.length)
        assertEquals(1, alarm.dismiss.ringDurationMinutes)
        assertEquals(10, alarm.dismiss.missionIdleTimeoutSeconds)
        assertEquals(30, alarm.awakeCheck.delayMinutes)
        assertEquals(90, alarm.awakeCheck.responseSeconds)
        assertEquals(10, alarm.smartWake.windowMinutes)
        // The phone source is no longer offered: an alarm saved with it is saved with the watch.
        assertEquals(SmartWakeSource.WATCH, alarm.smartWake.source)
        assertEquals(200, alarm.briefing.speechRatePercent)
        assertEquals(5, alarm.weatherAdjust.minutesEarlier)
        assertEquals(setOf(WeatherCondition.RAIN), alarm.weatherAdjust.conditions)
    }

    @Test
    fun `a default alarm is already normal`() {
        assertEquals(Alarm(), AlarmRules.normalize(Alarm()))
    }

    @Test
    fun `saving trims the label and turns the alarm on`() {
        val saved = AlarmRules.forSaving(Alarm(enabled = false, label = "  Gym  "))
        assertTrue(saved.enabled)
        assertEquals("Gym", saved.label)
    }

    @Test
    fun `only one-time alarms delete themselves after use`() {
        val once = Alarm(deleteAfterDismiss = true)
        assertTrue(AlarmRules.deletesAfterUse(once))
        assertTrue(AlarmRules.deletesAfterUse(once.copy(repeat = RepeatRule.Once(LocalDate.of(2026, 12, 1)))))
        // A single date is one occurrence too.
        assertTrue(AlarmRules.deletesAfterUse(once.copy(repeat = RepeatRule.SpecificDates(listOf(LocalDate.of(2026, 12, 1))))))
        assertFalse(AlarmRules.deletesAfterUse(once.copy(repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS))))
        assertFalse(AlarmRules.deletesAfterUse(once.copy(repeat = RepeatRule.SpecificDates(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2))))))
        assertFalse(AlarmRules.deletesAfterUse(Alarm()))
    }

    @Test
    fun `saving keeps a one-time alarm deleting itself, a repeating one is kept for good`() {
        assertTrue(AlarmRules.forSaving(Alarm(deleteAfterDismiss = true)).deleteAfterDismiss)
        assertFalse(AlarmRules.forSaving(Alarm()).deleteAfterDismiss)
        val weekly = AlarmRules.forSaving(Alarm(deleteAfterDismiss = true, repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS)))
        assertFalse(weekly.deleteAfterDismiss)
        // Made one-time again later, it stays.
        assertFalse(AlarmRules.forSaving(weekly.copy(repeat = RepeatRule.Once())).deleteAfterDismiss)
    }

    @Test
    fun `nearest picks the closest choice, ties to the smaller one`() {
        assertEquals(30, AlarmRules.nearest(AlarmRules.FADE_IN_SECONDS, 45))
        assertEquals(300, AlarmRules.nearest(AlarmRules.FADE_IN_SECONDS, 999))
        assertEquals(0, AlarmRules.nearest(AlarmRules.FADE_IN_SECONDS, -3))
    }

    @Test
    fun `weather choices never include unknown`() {
        assertFalse(WeatherCondition.UNKNOWN in AlarmRules.WEATHER_CHOICES)
        assertEquals(WeatherCondition.entries.size - 1, AlarmRules.WEATHER_CHOICES.size)
    }
}

class GroupOrderingTest {
    private val a = AlarmGroup(id = 1, name = "A", sortOrder = 0)
    private val b = AlarmGroup(id = 2, name = "B", sortOrder = 1)
    private val c = AlarmGroup(id = 3, name = "C", sortOrder = 2)

    @Test
    fun `moving renumbers only what changes`() {
        val changed = GroupOrdering.move(listOf(a, b, c), id = 3, delta = -1)
        assertEquals(listOf(c.copy(sortOrder = 1), b.copy(sortOrder = 2)), changed)
    }

    @Test
    fun `moving past the ends does nothing`() {
        assertEquals(emptyList<AlarmGroup>(), GroupOrdering.move(listOf(a, b, c), id = 1, delta = -1))
        assertEquals(emptyList<AlarmGroup>(), GroupOrdering.move(listOf(a, b, c), id = 3, delta = 1))
        assertEquals(emptyList<AlarmGroup>(), GroupOrdering.move(listOf(a, b, c), id = 42, delta = 1))
    }

    @Test
    fun `unordered sort orders are repaired`() {
        val messy = listOf(a.copy(sortOrder = 5), b.copy(sortOrder = 5), c.copy(sortOrder = 9))
        val changed = GroupOrdering.move(messy, id = 1, delta = 1)
        assertEquals(listOf(b.copy(sortOrder = 0), a.copy(sortOrder = 1), c.copy(sortOrder = 2)), changed)
    }

    @Test
    fun `names are trimmed, collapsed and limited`() {
        assertEquals("Night shift", GroupOrdering.cleanName("  Night   shift "))
        assertNull(GroupOrdering.cleanName("   "))
        assertEquals(GroupOrdering.NAME_MAX_LENGTH, GroupOrdering.cleanName("x".repeat(99))!!.length)
    }

    @Test
    fun `new groups get the least used colour`() {
        assertEquals(0, GroupOrdering.nextColorIndex(emptyList()))
        assertEquals(2, GroupOrdering.nextColorIndex(listOf(a.copy(colorIndex = 0), b.copy(colorIndex = 1))))
        assertEquals(1, GroupOrdering.nextColorIndex((0 until 5).map { AlarmGroup(name = "g", colorIndex = it) } + AlarmGroup(name = "x", colorIndex = 0)))
    }
}

class PreviewWaveformsTest {
    @Test
    fun `every pattern gives a few seconds that end on a vibration`() {
        VibrationPattern.entries.forEach { pattern ->
            val waveform = PreviewWaveforms.of(pattern)
            assertEquals(waveform.timings.size, waveform.amplitudes.size)
            assertTrue("$pattern too short", waveform.totalMillis >= 1_000L)
            assertTrue("$pattern too long", waveform.totalMillis <= 6_000L)
            assertTrue("$pattern ends on a pause", waveform.amplitudes.last() > 0)
            assertTrue(waveform.amplitudes.all { it in 0..255 })
            assertTrue(waveform.timings.all { it > 0 })
        }
    }

    @Test
    fun `escalating gets stronger`() {
        val amplitudes = PreviewWaveforms.of(VibrationPattern.ESCALATING).amplitudes.filter { it > 0 }
        assertEquals(amplitudes.sorted(), amplitudes)
    }
}

class PreviewVolumeTest {
    @Test
    fun `stream index matches the engine's rounding and floor`() {
        assertEquals(6, PreviewVolume.streamIndexFor(80, minIndex = 1, maxIndex = 7))
        assertEquals(1, PreviewVolume.streamIndexFor(1, minIndex = 0, maxIndex = 7))
        assertEquals(7, PreviewVolume.streamIndexFor(100, minIndex = 1, maxIndex = 7))
        assertEquals(0, PreviewVolume.streamIndexFor(50, minIndex = 0, maxIndex = 0))
    }

    @Test
    fun `gain is full when the stream is overridden`() {
        assertEquals(1f, PreviewVolume.playerGain(30, overrideSystemVolume = true))
        assertEquals(0.3f, PreviewVolume.playerGain(30, overrideSystemVolume = false))
        assertEquals(0.01f, PreviewVolume.playerGain(0, overrideSystemVolume = false))
    }
}
