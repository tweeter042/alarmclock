package io.github.tweeter042.alarmclock.feature.alarms.groups

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.alarms.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.alarms.testing.MainDispatcherRule
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AlarmGroupsViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val work = AlarmGroup(id = 1, name = "Work", sortOrder = 0)
    private val school = AlarmGroup(id = 2, name = "School", sortOrder = 1, colorIndex = 2)

    private fun TestScope.setUp(): Triple<AlarmGroupsViewModel, FakeAlarmRepository, MutableList<GroupsEvent>> {
        val repo = FakeAlarmRepository(
            alarms = listOf(
                Alarm(id = 1, time = AlarmTime(6, 0), groupId = 1),
                Alarm(id = 2, time = AlarmTime(7, 0), groupId = 1, enabled = false),
                Alarm(id = 3, time = AlarmTime(8, 0)),
            ),
            groups = listOf(work, school),
        )
        val vm = AlarmGroupsViewModel(repo)
        val events = mutableListOf<GroupsEvent>()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(dispatcher) { vm.state.collect {} }
        backgroundScope.launch(dispatcher) { vm.eventFlow.toList(events) }
        return Triple(vm, repo, events)
    }

    @Test
    fun `rows count alarms per group in order`() = runTest {
        val (vm) = setUp()
        val rows = vm.state.value.rows
        assertEquals(listOf("Work", "School"), rows.map { it.group.name })
        assertEquals(2, rows[0].alarmCount)
        assertEquals(1, rows[0].enabledCount)
        assertEquals(0, rows[1].alarmCount)
    }

    @Test
    fun `create cleans the name and reports the group`() = runTest {
        val (vm, repo, events) = setUp()
        vm.create("  Night  shift ", colorIndex = 7)
        val created = repo.groupsState.value.single { it.name == "Night shift" }
        assertEquals(2, created.colorIndex)
        assertEquals(2, created.sortOrder)
        assertEquals("Night shift", (events.single() as GroupsEvent.Created).group.name)
        vm.create("   ", colorIndex = 0)
        assertEquals(3, repo.groupsState.value.size)
    }

    @Test
    fun `update renames and recolours`() = runTest {
        val (vm, repo) = setUp()
        vm.update(work, "Office", 3)
        val updated = repo.groupsState.value.single { it.id == 1L }
        assertEquals("Office", updated.name)
        assertEquals(3, updated.colorIndex)
    }

    @Test
    fun `switching a group`() = runTest {
        val (vm, repo) = setUp()
        vm.setEnabled(work, false)
        assertFalse(repo.groupsState.value.single { it.id == 1L }.enabled)
    }

    @Test
    fun `delete keeps the alarms and undo restores everything`() = runTest {
        val (vm, repo, events) = setUp()
        vm.delete(work)
        assertTrue(repo.groupsState.value.none { it.id == 1L })
        assertNull(repo.getAlarm(1)?.groupId)
        assertNull(repo.getAlarm(2)?.groupId)
        val deleted = events.single() as GroupsEvent.Deleted
        assertEquals(listOf(1L, 2L), deleted.alarmIds)

        vm.restore(deleted.group, deleted.alarmIds)
        assertEquals(work, repo.groupsState.value.single { it.id == 1L })
        assertEquals(1L, repo.getAlarm(1)?.groupId)
        assertEquals(1L, repo.getAlarm(2)?.groupId)
        assertNull(repo.getAlarm(3)?.groupId)
    }

    @Test
    fun `groups move up and down`() = runTest {
        val (vm, repo) = setUp()
        vm.move(school, -1)
        assertEquals(listOf("School", "Work"), repo.getGroups().map { it.name })
        assertEquals(listOf("School", "Work"), vm.state.value.rows.map { it.group.name })
        vm.move(school, -1)
        assertEquals(listOf("School", "Work"), repo.getGroups().map { it.name })
    }
}
