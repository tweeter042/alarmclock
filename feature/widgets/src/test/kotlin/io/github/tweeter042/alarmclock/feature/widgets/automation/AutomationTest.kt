package io.github.tweeter042.alarmclock.feature.widgets.automation

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.widgets.common.MapExtras
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationContract as C

class AutomationActionParserTest {

    private fun parse(action: String?, vararg extras: Pair<String, Any?>) = AutomationActionParser.parse(action, MapExtras(*extras))

    private fun ok(action: AutomationAction) = AutomationParse.Ok(action)

    private fun error(error: AutomationParseError) = AutomationParse.Error(error)

    @Test
    fun `action names are the documented ones`() {
        assertEquals("io.github.tweeter042.alarmclock.action.ENABLE_GROUP", C.ACTION_ENABLE_GROUP)
        assertEquals("io.github.tweeter042.alarmclock.action.DISABLE_GROUP", C.ACTION_DISABLE_GROUP)
        assertEquals("io.github.tweeter042.alarmclock.action.DISABLE_ALL_ALARMS", C.ACTION_DISABLE_ALL_ALARMS)
        assertEquals("io.github.tweeter042.alarmclock.action.ENABLE_ALL_ALARMS", C.ACTION_ENABLE_ALL_ALARMS)
        assertEquals("io.github.tweeter042.alarmclock.action.START_NAP", C.ACTION_START_NAP)
        assertEquals("io.github.tweeter042.alarmclock.action.SKIP_NEXT", C.ACTION_SKIP_NEXT)
        assertEquals(6, C.ACTIONS.size)
    }

    @Test
    fun `group by name or id`() {
        assertEquals(ok(AutomationAction.SetGroupEnabled(GroupRef.ByName("Work days"), true)), parse(C.ACTION_ENABLE_GROUP, C.EXTRA_GROUP_NAME to "  Work days "))
        assertEquals(ok(AutomationAction.SetGroupEnabled(GroupRef.ById(4), false)), parse(C.ACTION_DISABLE_GROUP, C.EXTRA_GROUP_ID to 4L))
        assertEquals(ok(AutomationAction.SetGroupEnabled(GroupRef.ById(4), false)), parse(C.ACTION_DISABLE_GROUP, C.EXTRA_GROUP_ID to "4"))
        assertEquals(ok(AutomationAction.SetGroupEnabled(GroupRef.ById(4), false)), parse(C.ACTION_DISABLE_GROUP, C.EXTRA_GROUP_ID to 4))
    }

    @Test
    fun `the id wins over the name, and a blank id falls back to the name`() {
        assertEquals(
            ok(AutomationAction.SetGroupEnabled(GroupRef.ById(2), true)),
            parse(C.ACTION_ENABLE_GROUP, C.EXTRA_GROUP_ID to 2, C.EXTRA_GROUP_NAME to "Work"),
        )
        assertEquals(
            ok(AutomationAction.SetGroupEnabled(GroupRef.ByName("Work"), true)),
            parse(C.ACTION_ENABLE_GROUP, C.EXTRA_GROUP_ID to "", C.EXTRA_GROUP_NAME to "Work"),
        )
    }

    @Test
    fun `group actions need a group`() {
        assertEquals(error(AutomationParseError.MISSING_GROUP), parse(C.ACTION_ENABLE_GROUP))
        assertEquals(error(AutomationParseError.MISSING_GROUP), parse(C.ACTION_ENABLE_GROUP, C.EXTRA_GROUP_NAME to "   "))
        assertEquals(error(AutomationParseError.INVALID_GROUP_ID), parse(C.ACTION_DISABLE_GROUP, C.EXTRA_GROUP_ID to "abc"))
        assertEquals(error(AutomationParseError.INVALID_GROUP_ID), parse(C.ACTION_DISABLE_GROUP, C.EXTRA_GROUP_ID to -3))
    }

    @Test
    fun `all alarms on and off`() {
        assertEquals(ok(AutomationAction.SetAllAlarmsEnabled(false)), parse(C.ACTION_DISABLE_ALL_ALARMS))
        assertEquals(ok(AutomationAction.SetAllAlarmsEnabled(true)), parse(C.ACTION_ENABLE_ALL_ALARMS))
    }

    @Test
    fun `nap minutes default to 20 and are validated`() {
        assertEquals(ok(AutomationAction.StartNap(20)), parse(C.ACTION_START_NAP))
        assertEquals(ok(AutomationAction.StartNap(20)), parse(C.ACTION_START_NAP, C.EXTRA_MINUTES to ""))
        assertEquals(ok(AutomationAction.StartNap(45)), parse(C.ACTION_START_NAP, C.EXTRA_MINUTES to "45"))
        assertEquals(ok(AutomationAction.StartNap(30)), parse(C.ACTION_START_NAP, C.EXTRA_MINUTES to 30))
        assertEquals(error(AutomationParseError.INVALID_MINUTES), parse(C.ACTION_START_NAP, C.EXTRA_MINUTES to 0))
        assertEquals(error(AutomationParseError.INVALID_MINUTES), parse(C.ACTION_START_NAP, C.EXTRA_MINUTES to 721))
        assertEquals(error(AutomationParseError.INVALID_MINUTES), parse(C.ACTION_START_NAP, C.EXTRA_MINUTES to "soon"))
    }

    @Test
    fun `skip next with and without an alarm id`() {
        assertEquals(ok(AutomationAction.SkipNext(null)), parse(C.ACTION_SKIP_NEXT))
        assertEquals(ok(AutomationAction.SkipNext(null)), parse(C.ACTION_SKIP_NEXT, C.EXTRA_ALARM_ID to " "))
        assertEquals(ok(AutomationAction.SkipNext(12)), parse(C.ACTION_SKIP_NEXT, C.EXTRA_ALARM_ID to "12"))
        assertEquals(error(AutomationParseError.INVALID_ALARM_ID), parse(C.ACTION_SKIP_NEXT, C.EXTRA_ALARM_ID to 0))
        assertEquals(error(AutomationParseError.INVALID_ALARM_ID), parse(C.ACTION_SKIP_NEXT, C.EXTRA_ALARM_ID to "x"))
    }

    @Test
    fun `unknown actions`() {
        assertEquals(error(AutomationParseError.UNKNOWN_ACTION), parse("io.github.tweeter042.alarmclock.action.SELF_DESTRUCT"))
        assertEquals(error(AutomationParseError.UNKNOWN_ACTION), parse(null))
    }
}

class AutomationExecutorTest {

    private class MemoryStore(var ids: Set<Long>? = null) : AutomationMemory {
        override suspend fun disabledByAutomation(): Set<Long>? = ids
        override suspend fun setDisabledByAutomation(ids: Set<Long>?) {
            this.ids = ids
        }
    }

    private val clock = TestClock() // Sunday 29 Nov 2026 22:30
    private val alarms = FakeAlarmRepository()
    private val engine = FakeAlarmEngine(alarms, clock)
    private val memory = MemoryStore()
    private val executor = AutomationExecutor(alarms, engine, memory)

    @Test
    fun `groups are switched by name, ignoring case and spaces`() = runTest {
        alarms.upsertGroup(AlarmGroup(id = 1, name = "Work days", enabled = true))
        alarms.upsertGroup(AlarmGroup(id = 2, name = "Weekend", enabled = true))
        val result = executor.execute(AutomationAction.SetGroupEnabled(GroupRef.ByName("work DAYS "), false))
        assertEquals(AutomationResult.GroupChanged("Work days", enabled = false, count = 1, changed = true), result)
        assertFalse(alarms.getGroups().first { it.id == 1L }.enabled)
        assertTrue(alarms.getGroups().first { it.id == 2L }.enabled)
    }

    @Test
    fun `groups by id, already in that state, or missing`() = runTest {
        alarms.upsertGroup(AlarmGroup(id = 7, name = "Night shift", enabled = false))
        assertEquals(
            AutomationResult.GroupChanged("Night shift", enabled = false, count = 1, changed = false),
            executor.execute(AutomationAction.SetGroupEnabled(GroupRef.ById(7), false)),
        )
        assertEquals(AutomationResult.Failed(AutomationError.GROUP_NOT_FOUND), executor.execute(AutomationAction.SetGroupEnabled(GroupRef.ById(8), true)))
        assertEquals(AutomationResult.Failed(AutomationError.GROUP_NOT_FOUND), executor.execute(AutomationAction.SetGroupEnabled(GroupRef.ByName("Vacation"), true)))
    }

    @Test
    fun `all off remembers what it turned off and all on brings exactly those back`() = runTest {
        alarms.upsert(Alarm(id = 1, enabled = true, repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS)))
        alarms.upsert(Alarm(id = 2, enabled = true))
        alarms.upsert(Alarm(id = 3, enabled = false, repeat = RepeatRule.Weekly(IsoDays.WEEKEND)))
        assertEquals(AutomationResult.AllAlarmsChanged(enabled = false, count = 2), executor.execute(AutomationAction.SetAllAlarmsEnabled(false)))
        assertTrue(alarms.getAlarms().none { it.enabled })
        assertEquals(setOf(1L, 2L), memory.ids)

        assertEquals(AutomationResult.AllAlarmsChanged(enabled = true, count = 2), executor.execute(AutomationAction.SetAllAlarmsEnabled(true)))
        assertEquals(setOf(1L, 2L), alarms.getAlarms().filter { it.enabled }.map { it.id }.toSet())
        assertNull(memory.ids)
    }

    @Test
    fun `a second all off keeps the first record`() = runTest {
        alarms.upsert(Alarm(id = 1, enabled = true))
        executor.execute(AutomationAction.SetAllAlarmsEnabled(false))
        assertEquals(AutomationResult.AllAlarmsChanged(enabled = false, count = 0), executor.execute(AutomationAction.SetAllAlarmsEnabled(false)))
        assertEquals(setOf(1L), memory.ids)
    }

    @Test
    fun `all on without a record turns on repeating alarms only`() = runTest {
        alarms.upsert(Alarm(id = 1, enabled = false, repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS)))
        alarms.upsert(Alarm(id = 2, enabled = false, repeat = RepeatRule.Once()))
        assertEquals(AutomationResult.AllAlarmsChanged(enabled = true, count = 1), executor.execute(AutomationAction.SetAllAlarmsEnabled(true)))
        assertTrue(alarms.getAlarm(1)!!.enabled)
        assertFalse(alarms.getAlarm(2)!!.enabled)
    }

    @Test
    fun `nap`() = runTest {
        assertEquals(AutomationResult.NapStarted(25, clock.now + 25 * 60_000L), executor.execute(AutomationAction.StartNap(25)))
        assertTrue("nap:25" in engine.calls)
    }

    @Test
    fun `skip a repeating alarm by id`() = runTest {
        alarms.upsert(Alarm(id = 4, time = AlarmTime(7, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        val result = executor.execute(AutomationAction.SkipNext(4)) as AutomationResult.Skipped
        assertTrue("skip:4" in engine.calls)
        assertFalse(result.turnedOff)
        assertEquals(clock.at(java.time.LocalDate.of(2026, 11, 30), 7, 0), result.occurrenceAt)
    }

    @Test
    fun `skipping a one-time alarm turns it off`() = runTest {
        alarms.upsert(Alarm(id = 4, time = AlarmTime(7, 0), repeat = RepeatRule.Once()))
        val result = executor.execute(AutomationAction.SkipNext(4)) as AutomationResult.Skipped
        assertTrue(result.turnedOff)
        assertTrue("dismissUpcoming:4" in engine.calls)
        assertFalse(alarms.getAlarm(4)!!.enabled)
    }

    @Test
    fun `skip next without an id picks the next alarm, not a nap`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(8, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        alarms.upsert(Alarm(id = 2, time = AlarmTime(6, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        engine.next.value = NextAlarm(RingKind.NAP, sourceId = 99, triggerAt = clock.now + 600_000L, label = "")
        executor.execute(AutomationAction.SkipNext(null))
        assertEquals(listOf("skip:2"), engine.calls.filter { it.startsWith("skip") })
    }

    @Test
    fun `skip next uses the engine's next alarm when it is an alarm`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(8, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        alarms.upsert(Alarm(id = 2, time = AlarmTime(6, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        engine.next.value = NextAlarm(RingKind.ALARM, sourceId = 1, triggerAt = clock.now + 600_000L, label = "")
        executor.execute(AutomationAction.SkipNext(null))
        assertEquals(listOf("skip:1"), engine.calls.filter { it.startsWith("skip") })
    }

    @Test
    fun `skip errors`() = runTest {
        assertEquals(AutomationResult.Failed(AutomationError.NOTHING_TO_SKIP), executor.execute(AutomationAction.SkipNext(null)))
        assertEquals(AutomationResult.Failed(AutomationError.ALARM_NOT_FOUND), executor.execute(AutomationAction.SkipNext(5)))
        alarms.upsert(Alarm(id = 5, enabled = false))
        assertEquals(AutomationResult.Failed(AutomationError.ALARM_OFF), executor.execute(AutomationAction.SkipNext(5)))
    }
}
