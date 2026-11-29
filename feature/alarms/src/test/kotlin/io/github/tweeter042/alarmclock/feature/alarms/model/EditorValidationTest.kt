package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class EditorValidationTest {

    private val now = LocalDateTime.of(2026, 11, 28, 23, 36)

    private fun issues(alarm: Alarm, mode: RepeatMode = RepeatPresets.modeOf(alarm.repeat)) = EditorValidation.validate(alarm, mode, now)

    @Test
    fun `a default alarm has no problems`() {
        assertEquals(emptyList<EditorIssue>(), issues(Alarm()))
        assertTrue(EditorValidation.canSave(issues(Alarm())))
    }

    @Test
    fun `once on a past date and time is an error`() {
        val earlierToday = Alarm(time = AlarmTime(6, 30), repeat = RepeatRule.Once(LocalDate.of(2026, 11, 28)))
        assertEquals(listOf(EditorIssue.ONCE_DATE_PASSED), issues(earlierToday))
        val laterToday = Alarm(time = AlarmTime(23, 50), repeat = RepeatRule.Once(LocalDate.of(2026, 11, 28)))
        assertEquals(emptyList<EditorIssue>(), issues(laterToday))
        val tomorrow = Alarm(time = AlarmTime(6, 30), repeat = RepeatRule.Once(LocalDate.of(2026, 11, 29)))
        assertEquals(emptyList<EditorIssue>(), issues(tomorrow))
    }

    @Test
    fun `custom days without a day are an error`() {
        assertEquals(listOf(EditorIssue.NO_DAYS), issues(Alarm(repeat = RepeatRule.Weekly(emptySet())), RepeatMode.CUSTOM_DAYS))
        assertFalse(EditorValidation.canSave(issues(Alarm(repeat = RepeatRule.Weekly(emptySet())), RepeatMode.CUSTOM_DAYS)))
    }

    @Test
    fun `specific dates need a future date`() {
        assertEquals(listOf(EditorIssue.NO_DATES), issues(Alarm(repeat = RepeatRule.SpecificDates(emptyList()))))
        val past = Alarm(time = AlarmTime(6, 30), repeat = RepeatRule.SpecificDates(listOf(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 28))))
        assertEquals(listOf(EditorIssue.DATES_PASSED), issues(past))
        val mixed = past.copy(repeat = RepeatRule.SpecificDates(listOf(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1))))
        assertEquals(emptyList<EditorIssue>(), issues(mixed))
    }

    @Test
    fun `a rotation without a working day is an error`() {
        val rule = RepeatRule.Rotation(LocalDate.of(2026, 11, 1), listOf(false, false, false))
        assertEquals(listOf(EditorIssue.ROTATION_NO_ON_DAY), issues(Alarm(repeat = rule)))
    }

    @Test
    fun `an empty playlist is an error unless the alarm only vibrates`() {
        val playlist = Alarm(sound = SoundConfig(source = SoundSource.Playlist(emptyList())))
        assertEquals(listOf(EditorIssue.PLAYLIST_EMPTY), issues(playlist))
        assertEquals(emptyList<EditorIssue>(), issues(playlist.copy(sound = playlist.sound.copy(vibrateOnly = true))))
        val filled = Alarm(sound = SoundConfig(source = SoundSource.Playlist(listOf(PlaylistItem("content://a", "A")))))
        assertEquals(emptyList<EditorIssue>(), issues(filled))
    }

    @Test
    fun `a broken Spotify URI is an error`() {
        val bad = Alarm(sound = SoundConfig(source = SoundSource.Spotify("spotify:track:short", "x")))
        assertEquals(listOf(EditorIssue.SPOTIFY_INVALID), issues(bad))
        val good = Alarm(sound = SoundConfig(source = SoundSource.Spotify("spotify:track:4uLU6hMCjMI75M1A2tKUQC", "x")))
        assertEquals(emptyList<EditorIssue>(), issues(good))
    }

    @Test
    fun `vibrate only without vibration is an error`() {
        val alarm = Alarm(sound = SoundConfig(vibrateOnly = true), vibration = VibrationConfig(enabled = false))
        assertEquals(listOf(EditorIssue.VIBRATE_ONLY_WITHOUT_VIBRATION), issues(alarm))
    }

    @Test
    fun `weather adjustment needs a condition`() {
        val alarm = Alarm(weatherAdjust = WeatherAdjustConfig(enabled = true, conditions = emptySet()))
        assertEquals(listOf(EditorIssue.WEATHER_NO_CONDITIONS), issues(alarm))
        assertEquals(emptyList<EditorIssue>(), issues(alarm.copy(weatherAdjust = alarm.weatherAdjust.copy(enabled = false))))
    }

    @Test
    fun `sunrise needs the screen or a light`() {
        val nothing = Alarm(sunrise = SunriseConfig(enabled = true, useScreen = false, useLights = false))
        assertEquals(listOf(EditorIssue.SUNRISE_NO_OUTPUT), issues(nothing))
        val lightsWithout = Alarm(sunrise = SunriseConfig(enabled = true, useScreen = false, useLights = true))
        assertEquals(listOf(EditorIssue.SUNRISE_NO_OUTPUT), issues(lightsWithout))
        val screenAndNoLights = Alarm(sunrise = SunriseConfig(enabled = true, useScreen = true, useLights = true))
        assertEquals(listOf(EditorIssue.SUNRISE_NO_LIGHTS), issues(screenAndNoLights))
        // A warning does not block saving.
        assertTrue(EditorValidation.canSave(issues(screenAndNoLights)))
        val lights = Alarm(sunrise = SunriseConfig(enabled = true, useScreen = false, useLights = true, lightDeviceIds = listOf("lamp")))
        assertEquals(emptyList<EditorIssue>(), issues(lights))
    }

    @Test
    fun `mission snooze styles warn without missions`() {
        val alarm = Alarm(snooze = SnoozeConfig(mode = SnoozeMode.MISSION_TO_SNOOZE))
        assertEquals(listOf(EditorIssue.SNOOZE_MODE_NEEDS_MISSIONS), issues(alarm))
        assertEquals(IssueSeverity.WARNING, EditorIssue.SNOOZE_MODE_NEEDS_MISSIONS.severity)
        assertEquals(emptyList<EditorIssue>(), issues(alarm.copy(missions = listOf(MissionConfig(MissionType.MATH)))))
        assertEquals(emptyList<EditorIssue>(), issues(alarm.copy(snooze = alarm.snooze.copy(enabled = false))))
        assertEquals(
            listOf(EditorIssue.SNOOZE_MODE_NEEDS_MISSIONS),
            issues(Alarm(snooze = SnoozeConfig(mode = SnoozeMode.HARDER_EACH_TIME))),
        )
    }

    @Test
    fun `errors are separated from warnings`() {
        val alarm = Alarm(
            repeat = RepeatRule.SpecificDates(emptyList()),
            snooze = SnoozeConfig(mode = SnoozeMode.HARDER_EACH_TIME),
        )
        val all = issues(alarm)
        assertEquals(listOf(EditorIssue.NO_DATES, EditorIssue.SNOOZE_MODE_NEEDS_MISSIONS), all)
        assertEquals(listOf(EditorIssue.NO_DATES), EditorValidation.errors(all))
    }
}
