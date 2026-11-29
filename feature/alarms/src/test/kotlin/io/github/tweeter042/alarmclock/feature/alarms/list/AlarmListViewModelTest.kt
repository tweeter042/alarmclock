package io.github.tweeter042.alarmclock.feature.alarms.list

import androidx.lifecycle.SavedStateHandle
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmSection
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmSnooze
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeHolidayProvider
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

class AlarmListViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val work = AlarmGroup(id = 1, name = "Work", sortOrder = 0)
    private val weekday = Alarm(id = 1, time = AlarmTime(6, 30), label = "Wake up", repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS), groupId = 1)
    private val gym = Alarm(id = 2, time = AlarmTime(18, 0), label = "Gym", repeat = RepeatRule.Weekly(setOf(2, 4)), groupId = 1, enabled = false)
    private val once = Alarm(id = 3, time = AlarmTime(7, 0))

    private class Harness(val vm: AlarmListViewModel, val repo: FakeAlarmRepository, val engine: FakeAlarmEngine, val events: MutableList<AlarmListEvent>)

    private fun TestScope.harness(
        alarms: List<Alarm> = listOf(weekday, gym, once),
        groups: List<AlarmGroup> = listOf(work),
        saved: SavedStateHandle = SavedStateHandle(),
        holidays: Set<LocalDate> = emptySet(),
        repo: FakeAlarmRepository = FakeAlarmRepository(alarms, groups),
        failRings: Boolean = false,
    ): Harness {
        val engine = FakeAlarmEngine(repo, nowMillis = { TestTime.NOW_MILLIS }).also { it.failRings = failRings }
        val vm = AlarmListViewModel(saved, repo, engine, FakeHolidayProvider(holidays), FixedUiClock(TestTime.NOW_MILLIS, TestTime.ZONE))
        val events = mutableListOf<AlarmListEvent>()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(dispatcher) { vm.state.collect {} }
        backgroundScope.launch(dispatcher) { vm.eventFlow.toList(events) }
        return Harness(vm, repo, engine, events)
    }

    @Test
    fun `state groups alarms and carries the next alarm and holidays`() = runTest {
        val holiday = LocalDate.of(2026, 12, 5)
        val h = harness(holidays = setOf(holiday))
        h.engine.next.value = NextAlarm(RingKind.ALARM, 3, TestTime.NOW_MILLIS + 3_600_000L, "")
        val state = h.vm.state.value
        assertTrue(state.loaded)
        assertEquals(3, state.alarms.size)
        val group = state.sections[0] as AlarmSection.Group
        assertEquals(listOf(1L, 2L), group.alarms.map { it.id })
        assertEquals(listOf(3L), (state.sections[1] as AlarmSection.Ungrouped).alarms.map { it.id })
        assertEquals(3L, state.nextAlarm?.sourceId)
        assertEquals(setOf(holiday), state.holidays)
        assertFalse(state.isEmpty)
    }

    @Test
    fun `the snoozed alarms come from the engine's rings, a failing ring flow only leaves them out`() = runTest {
        val h = harness()
        assertEquals(emptyMap<Long, AlarmSnooze>(), h.vm.state.value.snoozes)
        val occurrence = TestTime.NOW_MILLIS - 6 * 60_000L
        val until = TestTime.NOW_MILLIS + 9 * 60_000L
        h.engine.rings.value = listOf(
            ActiveRing("snoozed", RingKind.ALARM, once.id, once, occurrence, occurrence, state = RingState.SNOOZED, snoozedUntil = until),
            ActiveRing("awake", RingKind.ALARM, weekday.id, weekday, occurrence, occurrence, state = RingState.AWAKE_CHECK, awakeCheckDueAt = until),
        )
        assertEquals(mapOf(once.id to AlarmSnooze(until, occurrence)), h.vm.state.value.snoozes)
        h.engine.rings.value = emptyList()
        assertEquals(emptyMap<Long, AlarmSnooze>(), h.vm.state.value.snoozes)

        val failing = harness(failRings = true)
        assertTrue(failing.vm.state.value.loaded)
        assertEquals(3, failing.vm.state.value.alarms.size)
        assertEquals(emptyMap<Long, AlarmSnooze>(), failing.vm.state.value.snoozes)
    }

    @Test
    fun `an empty list is reported as empty once loaded`() = runTest {
        val h = harness(alarms = emptyList(), groups = emptyList())
        assertTrue(h.vm.state.value.isEmpty)
    }

    @Test
    fun `switching an alarm and a group`() = runTest {
        val h = harness()
        h.vm.setEnabled(gym, true)
        assertTrue(h.repo.getAlarm(2)!!.enabled)
        h.vm.setGroupEnabled(work, false)
        assertFalse(h.repo.groupsState.value.single().enabled)
    }

    @Test
    fun `delete reports the alarm and restore brings it back with its id`() = runTest {
        val h = harness()
        h.vm.delete(weekday)
        assertNull(h.repo.getAlarm(1))
        val event = h.events.single() as AlarmListEvent.Deleted
        assertEquals(listOf(weekday), event.alarms)
        h.vm.restore(event.alarms)
        assertEquals("Wake up", h.repo.getAlarm(1)?.label)
    }

    @Test
    fun `duplicate inserts a copy`() = runTest {
        val h = harness()
        h.vm.duplicate(weekday)
        val copies = h.repo.alarmsState.value.filter { it.label == "Wake up" }
        assertEquals(2, copies.size)
        assertTrue(copies.any { it.id > 3 })
        assertEquals(AlarmListEvent.Duplicated(1), h.events.single())
    }

    @Test
    fun `skip next and undo go through the engine`() = runTest {
        val h = harness()
        h.vm.skipNext(weekday)
        assertEquals(listOf(1L), h.engine.skipped)
        val event = h.events.single() as AlarmListEvent.SkipSet
        // Saturday night: the next weekday ring is Monday 30 November at 06:30.
        assertEquals(TestTime.NOW.withDayOfMonth(30).withHour(6).withMinute(30).toInstant().toEpochMilli(), event.skippedAt)
        assertEquals(weekday.id, event.alarm.id)
        h.vm.clearSkip(weekday)
        assertEquals(listOf(1L), h.engine.clearedSkips)
        assertNull(h.repo.getAlarm(1)?.skippedOccurrenceAt)
        assertEquals(AlarmListEvent.SkipCleared, h.events.last())
    }

    @Test
    fun `nothing to skip is reported`() = runTest {
        val h = harness()
        h.vm.skipNext(gym.copy(id = 99))
        assertEquals(AlarmListEvent.NothingToSkip, h.events.single())
    }

    @Test
    fun `test ring rings the alarm switched on, in a few seconds`() = runTest {
        val h = harness()
        h.vm.testRing(gym)
        val (alarm, delay) = h.engine.testRings.single()
        assertTrue(alarm.enabled)
        assertEquals(AlarmListViewModel.TEST_DELAY_SECONDS, delay)
        assertEquals(AlarmListEvent.TestScheduled, h.events.single())
    }

    @Test
    fun `naps start through the engine, invalid lengths are ignored`() = runTest {
        val h = harness()
        h.vm.startNap(15)
        h.vm.startNap(0)
        assertEquals(listOf(15), h.engine.naps)
        assertEquals(AlarmListEvent.NapStarted(TestTime.NOW_MILLIS + 15 * 60_000L), h.events.single())
    }

    @Test
    fun `turn all on and off counts only what changes`() = runTest {
        val h = harness()
        h.vm.setAllEnabled(false)
        assertTrue(h.repo.alarmsState.value.none { it.enabled })
        assertEquals(AlarmListEvent.EnabledChanged(2, false), h.events.last())
        h.vm.setAllEnabled(false)
        assertEquals(AlarmListEvent.EnabledChanged(0, false), h.events.last())
        h.vm.setAllEnabled(true)
        assertEquals(AlarmListEvent.EnabledChanged(3, true), h.events.last())
    }

    @Test
    fun `multi-select with bulk on and off`() = runTest {
        val h = harness()
        h.vm.startSelection(weekday)
        assertTrue(h.vm.state.value.selectionMode)
        assertEquals(setOf(1L), h.vm.state.value.selection)
        h.vm.toggleSelected(once)
        assertEquals(setOf(1L, 3L), h.vm.state.value.selection)
        h.vm.toggleSelected(once)
        assertEquals(setOf(1L), h.vm.state.value.selection)
        h.vm.toggleSelectAll()
        assertTrue(h.vm.state.value.allSelected)
        h.vm.toggleSelectAll()
        assertEquals(emptySet<Long>(), h.vm.state.value.selection)
        assertTrue(h.vm.state.value.selectionMode)

        h.vm.toggleSelected(weekday)
        h.vm.toggleSelected(once)
        h.vm.setSelectedEnabled(false)
        assertFalse(h.repo.getAlarm(1)!!.enabled)
        assertFalse(h.repo.getAlarm(3)!!.enabled)
        assertFalse(h.vm.state.value.selectionMode)
        assertEquals(AlarmListEvent.EnabledChanged(2, false), h.events.last())
    }

    @Test
    fun `bulk delete, duplicate and nothing selected`() = runTest {
        val h = harness()
        h.vm.enterSelectionMode()
        h.vm.deleteSelected()
        assertTrue(h.events.isEmpty())
        h.vm.toggleSelected(weekday)
        h.vm.toggleSelected(gym)
        h.vm.duplicateSelected()
        assertEquals(5, h.repo.alarmsState.value.size)
        assertEquals(AlarmListEvent.Duplicated(2), h.events.last())

        h.vm.startSelection(once)
        h.vm.deleteSelected()
        assertNull(h.repo.getAlarm(3))
        assertEquals(AlarmListEvent.Deleted(listOf(once)), h.events.last())
    }

    @Test
    fun `move to a group, out of groups and into a new group`() = runTest {
        val h = harness()
        h.vm.startSelection(once)
        h.vm.moveSelected(work)
        assertEquals(1L, h.repo.getAlarm(3)?.groupId)
        assertEquals(AlarmListEvent.Moved(1, "Work"), h.events.last())

        h.vm.startSelection(once)
        h.vm.moveSelected(null)
        assertNull(h.repo.getAlarm(3)?.groupId)
        assertEquals(AlarmListEvent.Moved(1, null), h.events.last())

        h.vm.startSelection(once)
        h.vm.toggleSelected(weekday)
        h.vm.moveSelectedToNewGroup("  Night   shift ")
        val group = h.repo.groupsState.value.single { it.name == "Night shift" }
        assertEquals(group.id, h.repo.getAlarm(3)?.groupId)
        assertEquals(group.id, h.repo.getAlarm(1)?.groupId)
        assertEquals(AlarmListEvent.Moved(2, "Night shift"), h.events.last())
    }

    @Test
    fun `collapsed groups and the selection survive process death`() = runTest {
        val saved = SavedStateHandle()
        val h = harness(saved = saved)
        h.vm.toggleCollapsed(1)
        h.vm.startSelection(weekday)
        assertTrue((h.vm.state.value.sections[0] as AlarmSection.Group).collapsed)

        val restored = harness(saved = saved, repo = h.repo)
        val state = restored.vm.state.value
        assertTrue((state.sections[0] as AlarmSection.Group).collapsed)
        assertTrue(state.selectionMode)
        assertEquals(setOf(1L), state.selection)

        restored.vm.toggleCollapsed(1)
        assertFalse((restored.vm.state.value.sections[0] as AlarmSection.Group).collapsed)
    }

    @Test
    fun `deleted alarms drop out of the selection`() = runTest {
        val h = harness()
        h.vm.startSelection(weekday)
        h.repo.delete(1)
        assertEquals(emptySet<Long>(), h.vm.state.value.selection)
    }

    @Test
    fun `failures are reported instead of crashing`() = runTest {
        val broken = object : io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository by FakeAlarmRepository(listOf(weekday)) {
            override suspend fun delete(id: Long): Unit = throw IllegalStateException("disk full")
        }
        val engine = FakeAlarmEngine()
        val vm = AlarmListViewModel(SavedStateHandle(), broken, engine, FakeHolidayProvider(), FixedUiClock(TestTime.NOW_MILLIS, TestTime.ZONE))
        val events = mutableListOf<AlarmListEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.eventFlow.toList(events) }
        vm.delete(weekday)
        assertEquals(listOf<AlarmListEvent>(AlarmListEvent.Failed), events)
        assertNotNull(broken.getAlarm(1))
    }
}
