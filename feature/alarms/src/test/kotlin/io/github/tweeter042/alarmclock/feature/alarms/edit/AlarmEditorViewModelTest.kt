package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.lifecycle.SavedStateHandle
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorAction
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorIssue
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.model.RepeatMode
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeHolidayProvider
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.alarms.testing.MainDispatcherRule
import io.github.tweeter042.alarmclock.feature.alarms.testing.TestTime
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class AlarmEditorViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val stored = Alarm(id = 4, time = AlarmTime(6, 30), label = "Wake up", repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS), enabled = false)

    private class Harness(
        val vm: AlarmEditorViewModel,
        val repo: FakeAlarmRepository,
        val engine: FakeAlarmEngine,
        val saved: SavedStateHandle,
        val events: MutableList<EditorEvent>,
    ) {
        val ready: EditorUiState.Ready get() = vm.state.value as EditorUiState.Ready
    }

    private fun TestScope.harness(
        route: AlarmEditRoute = AlarmEditRoute(alarmId = 4),
        repo: FakeAlarmRepository = FakeAlarmRepository(listOf(stored), listOf(AlarmGroup(id = 1, name = "Work"))),
        settings: AppSettings = AppSettings(),
        saved: SavedStateHandle = SavedStateHandle(),
        holidays: Set<LocalDate> = emptySet(),
        engine: FakeAlarmEngine = FakeAlarmEngine(repo, nowMillis = { TestTime.NOW_MILLIS }),
        droppedSounds: MutableList<Set<String>> = mutableListOf(),
    ): Harness {
        val vm = AlarmEditorViewModel(
            route = route,
            savedState = saved,
            repository = repo,
            engine = engine,
            settings = FakeSettingsRepository(settings),
            holidayProvider = FakeHolidayProvider(holidays),
            clock = FixedUiClock(TestTime.NOW_MILLIS, TestTime.ZONE),
            onSoundsDropped = { droppedSounds += it },
        )
        val events = mutableListOf<EditorEvent>()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(dispatcher) { vm.state.collect {} }
        backgroundScope.launch(dispatcher) { vm.eventFlow.toList(events) }
        return Harness(vm, repo, engine, saved, events)
    }

    @Test
    fun `an existing alarm is loaded`() = runTest {
        val h = harness()
        val state = h.ready
        assertFalse(state.editor.isNew)
        assertEquals(stored, state.alarm)
        assertEquals(RepeatMode.WEEKDAYS, state.editor.repeatMode)
        assertEquals(listOf("Work"), state.groups.map { it.name })
        assertFalse(state.editor.isDirty)
    }

    @Test
    fun `a missing alarm is reported`() = runTest {
        val h = harness(route = AlarmEditRoute(alarmId = 99))
        assertEquals(EditorUiState.NotFound, h.vm.state.value)
    }

    @Test
    fun `a new alarm starts from the defaults and the preset time`() = runTest {
        val defaults = AppSettings(alarmDefaults = Alarm(snooze = SnoozeConfig(durationMinutes = 9), label = "ignored"))
        val h = harness(route = AlarmEditRoute(presetHour = 5, presetMinute = 45), settings = defaults)
        val state = h.ready
        assertTrue(state.editor.isNew)
        assertEquals(0L, state.alarm.id)
        assertEquals(AlarmTime(5, 45), state.alarm.time)
        assertEquals(9, state.alarm.snooze.durationMinutes)
        assertEquals("", state.alarm.label)
        assertFalse(state.editor.isDirty)
    }

    @Test
    fun `without a preset a new alarm takes the next round half hour`() = runTest {
        val h = harness(route = AlarmEditRoute())
        // 23:36 → 00:00
        assertEquals(AlarmTime(0, 0), h.ready.alarm.time)
    }

    @Test
    fun `edits are applied, validated and kept for process death`() = runTest {
        val h = harness()
        h.vm.onAction(EditorAction.SetLabel("Run"))
        h.vm.onAction(EditorAction.SelectRepeatMode(RepeatMode.SPECIFIC_DATES, TestTime.NOW.toLocalDateTime()))
        // Saturday 23:36: the first date offered is Sunday the 29th.
        h.vm.onAction(EditorAction.RemoveDate(LocalDate.of(2026, 11, 29)))
        val state = h.ready
        assertTrue(state.editor.isDirty)
        assertEquals("Run", state.alarm.label)
        assertEquals(listOf(EditorIssue.NO_DATES), state.issues)

        // A new ViewModel over the same SavedStateHandle restores the draft without loading.
        val emptyRepo = FakeAlarmRepository()
        val restored = harness(saved = h.saved, repo = emptyRepo)
        assertEquals("Run", restored.ready.alarm.label)
        assertEquals(RepeatMode.SPECIFIC_DATES, restored.ready.editor.repeatMode)
        assertTrue(restored.ready.editor.isDirty)
    }

    @Test
    fun `saving turns the alarm on, trims the label and reports the next ring`() = runTest {
        val h = harness()
        h.vm.onAction(EditorAction.SetLabel("  Morning run "))
        h.vm.save()
        val saved = h.repo.getAlarm(4)!!
        assertTrue(saved.enabled)
        assertEquals("Morning run", saved.label)
        val event = h.events.single() as EditorEvent.Saved
        assertEquals(4L, event.alarmId)
        assertFalse(event.wasNew)
        // Saturday 23:36: the next weekday 06:30 is Monday the 30th.
        assertEquals(TestTime.NOW.withDayOfMonth(30).withHour(6).withMinute(30).toInstant().toEpochMilli(), event.nextAt)
        assertFalse(h.ready.editor.isDirty)
    }

    @Test
    fun `an alarm that deletes itself after use still does after it is edited and saved`() = runTest {
        val oneShot = Alarm(id = 8, time = AlarmTime(12, 0), label = "Pasta", deleteAfterDismiss = true)
        val h = harness(route = AlarmEditRoute(alarmId = 8), repo = FakeAlarmRepository(listOf(oneShot)))
        assertTrue(h.ready.alarm.deleteAfterDismiss)
        h.vm.onAction(EditorAction.SetLabel("Pasta water"))
        h.vm.onAction(EditorAction.SetTime(12, 10))

        // The draft comes back after process death with the flag, and is saved with it.
        val restored = harness(route = AlarmEditRoute(alarmId = 8), saved = h.saved, repo = h.repo)
        assertTrue(restored.ready.alarm.deleteAfterDismiss)
        restored.vm.save()
        val saved = h.repo.getAlarm(8)!!
        assertTrue(saved.deleteAfterDismiss)
        assertEquals("Pasta water", saved.label)
        assertEquals(AlarmTime(12, 10), saved.time)
        assertTrue(restored.ready.alarm.deleteAfterDismiss)
        assertFalse(restored.ready.editor.isDirty)
    }

    @Test
    fun `keeping an alarm that deletes itself saves it as a regular one`() = runTest {
        val oneShot = Alarm(id = 8, time = AlarmTime(12, 0), deleteAfterDismiss = true)
        val h = harness(route = AlarmEditRoute(alarmId = 8), repo = FakeAlarmRepository(listOf(oneShot)))
        h.vm.onAction(EditorAction.SetDeleteAfterDismiss(false))
        assertFalse(h.ready.alarm.deleteAfterDismiss)
        assertTrue(h.ready.editor.isDirty)
        h.vm.save()
        assertFalse(h.repo.getAlarm(8)!!.deleteAfterDismiss)
    }

    @Test
    fun `saving tells which sound files the stored alarm no longer plays`() = runTest {
        val playlist = SoundSource.Playlist(listOf(PlaylistItem("content://docs/a", "A"), PlaylistItem("content://docs/b", "B")))
        val repo = FakeAlarmRepository(listOf(stored.copy(sound = SoundConfig(source = playlist))))
        val dropped = mutableListOf<Set<String>>()
        val h = harness(repo = repo, droppedSounds = dropped)
        // "B" leaves the playlist, "C" joins it: only "B" is no longer played.
        val edited = SoundSource.Playlist(listOf(PlaylistItem("content://docs/a", "A"), PlaylistItem("content://docs/c", "C")))
        h.vm.onAction(EditorAction.UpdateSound(h.ready.alarm.sound.copy(source = edited)))
        h.vm.save()
        assertEquals(listOf(setOf("content://docs/b")), dropped)
        assertEquals(edited, h.repo.getAlarm(4)?.sound?.source)

        // A new alarm had no stored sound.
        val fresh = mutableListOf<Set<String>>()
        harness(route = AlarmEditRoute(alarmId = 0), droppedSounds = fresh).vm.save()
        assertEquals(emptyList<Set<String>>(), fresh)
    }

    @Test
    fun `saving a new alarm inserts it`() = runTest {
        val h = harness(route = AlarmEditRoute(presetHour = 7, presetMinute = 0))
        h.vm.save()
        val event = h.events.single() as EditorEvent.Saved
        assertTrue(event.wasNew)
        assertEquals(AlarmTime(7, 0), h.repo.getAlarm(event.alarmId)?.time)
        assertFalse(h.ready.editor.isNew)
    }

    @Test
    fun `errors block saving and open their section`() = runTest {
        val h = harness()
        h.vm.onAction(EditorAction.ToggleSection(EditorSection.REPEAT))
        h.vm.onAction(EditorAction.SelectRepeatMode(RepeatMode.CUSTOM_DAYS, TestTime.NOW.toLocalDateTime()))
        h.vm.onAction(EditorAction.SetWeekDays(emptySet()))
        h.vm.save()
        assertEquals(EditorEvent.Blocked(listOf(EditorIssue.NO_DAYS)), h.events.single())
        assertEquals(stored, h.repo.getAlarm(4))
        assertTrue(h.ready.editor.isExpanded(EditorSection.REPEAT))
    }

    @Test
    fun `when the engine cannot answer, the next ring is computed locally`() = runTest {
        val repo = FakeAlarmRepository(listOf(stored))
        val engine = FakeAlarmEngine(repo, nowMillis = { TestTime.NOW_MILLIS }).apply { failNextOccurrence = true }
        val h = harness(repo = repo, engine = engine)
        h.vm.save()
        assertNotNull((h.events.single() as EditorEvent.Saved).nextAt)
    }

    @Test
    fun `delete removes the stored alarm`() = runTest {
        val h = harness()
        h.vm.onAction(EditorAction.SetLabel("changed"))
        h.vm.delete()
        assertNull(h.repo.getAlarm(4))
        assertEquals(EditorEvent.Deleted(stored), h.events.single())
    }

    @Test
    fun `a new alarm cannot be deleted`() = runTest {
        val h = harness(route = AlarmEditRoute())
        h.vm.delete()
        assertTrue(h.events.isEmpty())
    }

    @Test
    fun `preview rings the unsaved settings`() = runTest {
        val h = harness()
        h.vm.onAction(EditorAction.SetTime(9, 15))
        h.vm.preview()
        val (alarm, delay) = h.engine.testRings.single()
        assertEquals(AlarmTime(9, 15), alarm.time)
        assertTrue(alarm.enabled)
        assertEquals(AlarmEditorViewModel.PREVIEW_DELAY_SECONDS, delay)
        assertEquals(EditorEvent.PreviewScheduled, h.events.single())
        // Nothing was saved.
        assertEquals(AlarmTime(6, 30), h.repo.getAlarm(4)?.time)
    }

    @Test
    fun `creating a group selects it, an existing name is reused`() = runTest {
        val h = harness()
        h.vm.createGroup(" Night shift ")
        val created = h.repo.groupsState.value.single { it.name == "Night shift" }
        assertEquals(created.id, h.ready.alarm.groupId)
        assertEquals(created.id, (h.events.last() as EditorEvent.GroupCreated).group.id)

        h.vm.createGroup("work")
        assertEquals(1L, h.ready.alarm.groupId)
        assertEquals(2, h.repo.groupsState.value.size)
    }

    @Test
    fun `holidays are loaded for the preview`() = runTest {
        val holiday = LocalDate.of(2026, 12, 10)
        val h = harness(holidays = setOf(holiday))
        assertEquals(setOf(holiday), h.ready.holidays)
    }

    @Test
    fun `a switched-off group is visible to the screen`() = runTest {
        val repo = FakeAlarmRepository(listOf(stored.copy(groupId = 1)), listOf(AlarmGroup(id = 1, name = "Work", enabled = false)))
        val h = harness(repo = repo)
        assertEquals("Work", h.ready.group?.name)
        assertFalse(h.ready.groupEnabled)
    }
}
