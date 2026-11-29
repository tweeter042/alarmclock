package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class EditorReducerTest {

    /** Saturday 28 November 2026, 23:36. */
    private val now = LocalDateTime.of(2026, 11, 28, 23, 36)
    private val today = now.toLocalDate()

    private fun start(alarm: Alarm = Alarm(id = 7, time = AlarmTime(6, 30))) = EditorState.start(alarm, isNew = false)

    private fun EditorState.then(vararg actions: EditorAction): EditorState = actions.fold(this) { s, a -> EditorReducer.reduce(s, a) }

    @Test
    fun `set time changes the time and forgets a pending skip`() {
        val state = start(Alarm(id = 1, time = AlarmTime(6, 30), repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS), skippedOccurrenceAt = 123L))
        val next = state.then(EditorAction.SetTime(7, 15))
        assertEquals(AlarmTime(7, 15), next.alarm.time)
        assertNull(next.alarm.skippedOccurrenceAt)
        assertTrue(next.isDirty)
    }

    @Test
    fun `invalid times are ignored`() {
        val state = start()
        assertSame(state, state.then(EditorAction.SetTime(24, 0)))
        assertSame(state, state.then(EditorAction.SetTime(5, 60)))
    }

    @Test
    fun `setting the same time keeps the skip`() {
        val state = start(Alarm(id = 1, time = AlarmTime(6, 30), repeat = RepeatRule.Weekly(IsoDays.ALL), skippedOccurrenceAt = 5L))
        assertEquals(5L, state.then(EditorAction.SetTime(6, 30)).alarm.skippedOccurrenceAt)
    }

    @Test
    fun `presets set their weekly days`() {
        val state = start()
        assertEquals(RepeatRule.Weekly(IsoDays.ALL), state.then(EditorAction.SelectRepeatMode(RepeatMode.EVERY_DAY, now)).alarm.repeat)
        assertEquals(RepeatRule.Weekly(IsoDays.WEEKDAYS), state.then(EditorAction.SelectRepeatMode(RepeatMode.WEEKDAYS, now)).alarm.repeat)
        assertEquals(RepeatRule.Weekly(IsoDays.WEEKEND), state.then(EditorAction.SelectRepeatMode(RepeatMode.WEEKENDS, now)).alarm.repeat)
    }

    @Test
    fun `custom days start from the current weekly days and stay custom`() {
        val state = start().then(
            EditorAction.SelectRepeatMode(RepeatMode.WEEKDAYS, now),
            EditorAction.SelectRepeatMode(RepeatMode.CUSTOM_DAYS, now),
        )
        assertEquals(RepeatMode.CUSTOM_DAYS, state.repeatMode)
        assertEquals(RepeatRule.Weekly(IsoDays.WEEKDAYS), state.alarm.repeat)
        // Selecting all days in custom mode keeps the chip on "Custom days".
        val all = state.then(EditorAction.SetWeekDays(IsoDays.ALL))
        assertEquals(RepeatMode.CUSTOM_DAYS, all.repeatMode)
    }

    @Test
    fun `custom days without anything remembered start on the next ring day`() {
        // 23:36 Saturday: 06:30 comes next on Sunday (ISO 7).
        val state = start().then(EditorAction.SelectRepeatMode(RepeatMode.CUSTOM_DAYS, now))
        assertEquals(RepeatRule.Weekly(setOf(7)), state.alarm.repeat)
    }

    @Test
    fun `toggling a day of a preset turns it into custom days`() {
        val state = start().then(
            EditorAction.SelectRepeatMode(RepeatMode.WEEKDAYS, now),
            EditorAction.SetWeekDays(IsoDays.WEEKDAYS + 6),
        )
        assertEquals(RepeatMode.CUSTOM_DAYS, state.repeatMode)
        assertEquals(setOf(1, 2, 3, 4, 5, 6), (state.alarm.repeat as RepeatRule.Weekly).days)
    }

    @Test
    fun `toggling from weekend days to every day selects the preset chip`() {
        val state = start().then(
            EditorAction.SelectRepeatMode(RepeatMode.WEEKENDS, now),
            EditorAction.SetWeekDays(IsoDays.ALL),
        )
        assertEquals(RepeatMode.EVERY_DAY, state.repeatMode)
    }

    @Test
    fun `switching modes remembers custom days, dates and rotation`() {
        val custom = start().then(
            EditorAction.SelectRepeatMode(RepeatMode.CUSTOM_DAYS, now),
            EditorAction.SetWeekDays(setOf(1, 3)),
            EditorAction.SelectRepeatMode(RepeatMode.EVERY_DAY, now),
            EditorAction.SelectRepeatMode(RepeatMode.CUSTOM_DAYS, now),
        )
        assertEquals(RepeatRule.Weekly(setOf(1, 3)), custom.alarm.repeat)

        val dates = start().then(
            EditorAction.SelectRepeatMode(RepeatMode.SPECIFIC_DATES, now),
            EditorAction.AddDate(LocalDate.of(2026, 12, 24)),
            EditorAction.SelectRepeatMode(RepeatMode.ONCE, now),
            EditorAction.SelectRepeatMode(RepeatMode.SPECIFIC_DATES, now),
        )
        assertEquals(listOf(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 24)), (dates.alarm.repeat as RepeatRule.SpecificDates).dates)

        val rotation = start().then(
            EditorAction.SelectRepeatMode(RepeatMode.SHIFT_ROTATION, now),
            EditorAction.ApplyRotationPreset(RotationPreset.TWO_ON_TWO_OFF),
            EditorAction.SelectRepeatMode(RepeatMode.WEEKDAYS, now),
            EditorAction.SelectRepeatMode(RepeatMode.SHIFT_ROTATION, now),
        )
        assertEquals(RotationPreset.TWO_ON_TWO_OFF.pattern, (rotation.alarm.repeat as RepeatRule.Rotation).pattern)
    }

    @Test
    fun `specific dates default to the next ring date`() {
        // 06:30 has passed today (23:36), so the first date is tomorrow.
        val state = start().then(EditorAction.SelectRepeatMode(RepeatMode.SPECIFIC_DATES, now))
        assertEquals(RepeatRule.SpecificDates(listOf(today.plusDays(1))), state.alarm.repeat)
        val evening = start(Alarm(id = 1, time = AlarmTime(23, 50))).then(EditorAction.SelectRepeatMode(RepeatMode.SPECIFIC_DATES, now))
        assertEquals(RepeatRule.SpecificDates(listOf(today)), evening.alarm.repeat)
    }

    @Test
    fun `a once date carries over to specific dates`() {
        val state = start().then(
            EditorAction.SetOnceDate(LocalDate.of(2026, 12, 5)),
            EditorAction.SelectRepeatMode(RepeatMode.SPECIFIC_DATES, now),
        )
        assertEquals(RepeatRule.SpecificDates(listOf(LocalDate.of(2026, 12, 5))), state.alarm.repeat)
    }

    @Test
    fun `dates are added sorted without duplicates and removed`() {
        val d1 = LocalDate.of(2026, 12, 10)
        val d2 = LocalDate.of(2026, 12, 3)
        val state = start().then(
            EditorAction.SelectRepeatMode(RepeatMode.SPECIFIC_DATES, now),
            EditorAction.AddDate(d1),
            EditorAction.AddDate(d2),
            EditorAction.AddDate(d1),
            EditorAction.RemoveDate(today.plusDays(1)),
        )
        assertEquals(listOf(d2, d1), (state.alarm.repeat as RepeatRule.SpecificDates).dates)
    }

    @Test
    fun `rotation starts as 4 on 2 off from today and can be edited`() {
        val state = start().then(EditorAction.SelectRepeatMode(RepeatMode.SHIFT_ROTATION, now))
        val rule = state.alarm.repeat as RepeatRule.Rotation
        assertEquals(today, rule.anchorDate)
        assertEquals(RotationPreset.FOUR_ON_TWO_OFF.pattern, rule.pattern)

        val edited = state.then(
            EditorAction.ToggleRotationDay(5),
            EditorAction.SetRotationLength(8),
            EditorAction.SetRotationAnchor(LocalDate.of(2026, 11, 2)),
        ).alarm.repeat as RepeatRule.Rotation
        assertEquals(listOf(true, true, true, true, false, true, false, false), edited.pattern)
        assertEquals(LocalDate.of(2026, 11, 2), edited.anchorDate)
    }

    @Test
    fun `rotation edits are ignored for other rules`() {
        val state = start()
        assertSame(state, state.then(EditorAction.ToggleRotationDay(0)))
    }

    @Test
    fun `label is limited and group ids must be real`() {
        val state = start().then(EditorAction.SetLabel("x".repeat(100)), EditorAction.SetGroup(0))
        assertEquals(AlarmRules.LABEL_MAX_LENGTH, state.alarm.label.length)
        assertNull(state.alarm.groupId)
        assertEquals(3L, state.then(EditorAction.SetGroup(3)).alarm.groupId)
    }

    @Test
    fun `vibrate only switches vibration on`() {
        val state = start(Alarm(id = 1, vibration = VibrationConfig(enabled = false)))
            .then(EditorAction.UpdateSound(SoundConfig(vibrateOnly = true)))
        assertTrue(state.alarm.sound.vibrateOnly)
        assertTrue(state.alarm.vibration.enabled)
    }

    @Test
    fun `sound values are kept in range`() {
        val state = start().then(EditorAction.UpdateSound(SoundConfig(volumePercent = 250, fadeInSeconds = 50)))
        assertEquals(100, state.alarm.sound.volumePercent)
        assertEquals(60, state.alarm.sound.fadeInSeconds)
    }

    @Test
    fun `snooze values are clamped and the minimum never exceeds the length`() {
        val state = start().then(EditorAction.UpdateSnooze(SnoozeConfig(durationMinutes = 45, maxCount = 99, minDurationMinutes = 40, decreaseStepMinutes = 0)))
        val snooze = state.alarm.snooze
        assertEquals(30, snooze.durationMinutes)
        assertEquals(10, snooze.maxCount)
        assertEquals(30, snooze.minDurationMinutes)
        assertEquals(1, snooze.decreaseStepMinutes)
    }

    @Test
    fun `sunrise duration snaps to an offered choice`() {
        val state = start().then(EditorAction.UpdateSunrise(SunriseConfig(enabled = true, durationMinutes = 17, lightDeviceIds = listOf("a", "a"))))
        assertEquals(15, state.alarm.sunrise.durationMinutes)
        assertEquals(listOf("a"), state.alarm.sunrise.lightDeviceIds)
    }

    @Test
    fun `following the app theme also drops the palette`() {
        val state = start().then(
            EditorAction.UpdateAppearance(RingAppearance(themeId = ThemeId.NEON, paletteId = "x")),
            EditorAction.UpdateAppearance(RingAppearance(themeId = null, paletteId = "x")),
        )
        assertNull(state.alarm.appearance.paletteId)
    }

    @Test
    fun `missions are replaced`() {
        val missions = listOf(MissionConfig(MissionType.MATH), MissionConfig(MissionType.SHAKE))
        assertEquals(missions, start().then(EditorAction.SetMissions(missions)).alarm.missions)
    }

    @Test
    fun `sections toggle but time stays open`() {
        val state = start()
        assertTrue(state.isExpanded(EditorSection.SOUND))
        assertFalse(state.then(EditorAction.ToggleSection(EditorSection.SOUND)).isExpanded(EditorSection.SOUND))
        assertTrue(state.then(EditorAction.ToggleSection(EditorSection.SNOOZE)).isExpanded(EditorSection.SNOOZE))
        assertTrue(state.then(EditorAction.ToggleSection(EditorSection.TIME)).isExpanded(EditorSection.TIME))
        val revealed = state.then(EditorAction.RevealIssues(setOf(EditorSection.HELPERS)))
        assertTrue(revealed.isExpanded(EditorSection.HELPERS))
    }

    @Test
    fun `dirty ignores timestamps and surrounding spaces`() {
        val state = start(Alarm(id = 1, label = "Gym"))
        assertFalse(state.isDirty)
        assertFalse(state.then(EditorAction.SetLabel(" Gym ")).isDirty)
        assertFalse(state.copy(alarm = state.alarm.copy(updatedAt = 99)).isDirty)
        assertTrue(state.then(EditorAction.SetLabel("Run")).isDirty)
    }

    @Test
    fun `the editor state survives a JSON round trip`() {
        val state = start().then(
            EditorAction.SelectRepeatMode(RepeatMode.CUSTOM_DAYS, now),
            EditorAction.SetWeekDays(setOf(2, 4)),
            EditorAction.SelectRepeatMode(RepeatMode.SHIFT_ROTATION, now),
            EditorAction.UpdateSound(SoundConfig(source = SoundSource.Spotify("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", "Morning"))),
            EditorAction.ToggleSection(EditorSection.WATCH),
        )
        val json = ModelJson.encodeToString(EditorState.serializer(), state)
        assertEquals(state, ModelJson.decodeFromString(EditorState.serializer(), json))
    }

    @Test
    fun `an alarm that deletes itself after use keeps doing so through every other edit`() {
        val oneShot = Alarm(id = 3, time = AlarmTime(12, 0), label = "Pasta", deleteAfterDismiss = true)
        val state = start(oneShot)
        assertTrue(state.alarm.deleteAfterDismiss)
        val edited = state.then(
            EditorAction.SetTime(12, 5),
            EditorAction.SetLabel("Pasta water"),
            EditorAction.SetOnceDate(today.plusDays(1)),
            EditorAction.UpdateSound(SoundConfig(volumePercent = 40)),
            EditorAction.UpdateSnooze(SnoozeConfig(durationMinutes = 3)),
            EditorAction.SetMissions(listOf(MissionConfig(MissionType.MATH))),
            EditorAction.ToggleSection(EditorSection.MISSIONS),
        )
        assertTrue(edited.alarm.deleteAfterDismiss)
        // Through process death too.
        val json = ModelJson.encodeToString(EditorState.serializer(), edited)
        assertTrue(ModelJson.decodeFromString(EditorState.serializer(), json).alarm.deleteAfterDismiss)
    }

    @Test
    fun `keeping an alarm that deletes itself is an edit`() {
        val state = start(Alarm(id = 3, time = AlarmTime(12, 0), deleteAfterDismiss = true))
        val kept = state.then(EditorAction.SetDeleteAfterDismiss(false))
        assertFalse(kept.alarm.deleteAfterDismiss)
        assertTrue(kept.isDirty)
        assertFalse(kept.then(EditorAction.SetDeleteAfterDismiss(true)).isDirty)
    }

    @Test
    fun `starting normalizes a weekly rule without days to once`() {
        val state = EditorState.start(Alarm(repeat = RepeatRule.Weekly(emptySet())), isNew = true)
        assertEquals(RepeatRule.Once(), state.alarm.repeat)
        assertEquals(RepeatMode.ONCE, state.repeatMode)
        assertFalse(state.isDirty)
    }
}
