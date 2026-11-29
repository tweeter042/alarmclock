package io.github.tweeter042.alarmclock.feature.widgets.common

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.widgets.glance.WidgetActions
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.FakeTimerRepository
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {
    private val extras = MapExtras(
        "int" to 5, "long" to 7L, "text" to " 42 ", "bad" to "x", "double" to 3.0, "frac" to 2.5,
        "true" to "Yes", "false" to 0, "bool" to true, "list" to arrayListOf(1, 2), "array" to intArrayOf(3, 4),
        "csv" to "5, 6 ;7", "null" to null,
    )

    @Test
    fun `numbers from many types`() {
        assertEquals(5, extras.int("int"))
        assertEquals(7, extras.int("long"))
        assertEquals(42, extras.int("text"))
        assertEquals(3, extras.int("double"))
        assertNull(extras.int("frac"))
        assertNull(extras.int("bad"))
        assertNull(extras.int("missing"))
        assertEquals(42L, extras.long("text"))
        assertEquals(5L, extras.long("int"))
    }

    @Test
    fun `booleans, strings and lists`() {
        assertEquals(true, extras.boolean("true"))
        assertEquals(false, extras.boolean("false"))
        assertEquals(true, extras.boolean("bool"))
        assertNull(extras.boolean("bad"))
        assertEquals("5", extras.string("int"))
        assertNull(extras.string("bool"))
        assertEquals(listOf(1, 2), extras.intList("list"))
        assertEquals(listOf(3, 4), extras.intList("array"))
        assertEquals(listOf(5, 6, 7), extras.intList("csv"))
        assertTrue("null" in extras)
        assertNull(extras.raw("null"))
    }
}

class TimerStarterTest {
    private val clock = TestClock()
    private val timers = FakeTimerRepository()
    private val engine = FakeAlarmEngine(clock = clock, timerRepository = timers)
    private val starter = TimerStarter(timers, engine) { clock.now }

    @Test
    fun `a new timer runs and is registered with the engine`() = runTest {
        val id = starter.startNew(90_000L, " Pasta ")
        val timer = timers.getTimer(id)!!
        assertEquals(TimerState.RUNNING, timer.state)
        assertEquals("Pasta", timer.label)
        assertEquals(clock.now + 90_000L, timer.endAt)
        assertEquals(listOf("scheduleTimer:$id@${clock.now + 90_000L}"), engine.calls)
    }

    @Test
    fun `lengths are clamped to what the timer screen allows`() = runTest {
        val id = starter.startNew(10L, "")
        assertEquals(TimerStarter.MIN_DURATION_MS, timers.getTimer(id)!!.durationMs)
    }

    @Test
    fun `stopping resets to idle and cancels`() = runTest {
        timers.upsert(TimerModel(id = 3, durationMs = 60_000L, state = TimerState.RINGING, endAt = clock.now))
        starter.stop(timers.getTimer(3)!!)
        assertEquals(TimerState.IDLE, timers.getTimer(3)!!.state)
        assertEquals(60_000L, timers.getTimer(3)!!.remainingMs)
        assertTrue("cancelTimer:3" in engine.calls)
    }
}

class WidgetActionsTest {
    private val clock = TestClock()
    private val alarms = FakeAlarmRepository()
    private val timers = FakeTimerRepository()
    private val engine = FakeAlarmEngine(alarms, clock, timers)
    private val actions = WidgetActions(alarms, timers, engine) { clock.now }

    @Test
    fun `skip a repeating alarm, turn off a one-time alarm, ignore others`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(7, 0), repeat = RepeatRule.Weekly(IsoDays.ALL)))
        alarms.upsert(Alarm(id = 2, time = AlarmTime(8, 0)))
        alarms.upsert(Alarm(id = 3, enabled = false, time = AlarmTime(9, 0)))
        assertTrue(actions.skipNext(1))
        assertTrue(actions.skipNext(2))
        assertFalse(actions.skipNext(3))
        assertFalse(actions.skipNext(99))
        assertEquals(listOf("skip:1", "dismissUpcoming:2"), engine.calls)
        assertFalse(alarms.getAlarm(2)!!.enabled)
    }

    @Test
    fun `undo, switches, nap and timers`() = runTest {
        alarms.upsert(Alarm(id = 1, time = AlarmTime(7, 0), repeat = RepeatRule.Weekly(IsoDays.ALL), skippedOccurrenceAt = 5L))
        actions.undoSkip(1)
        assertNull(alarms.getAlarm(1)!!.skippedOccurrenceAt)
        actions.setEnabled(1, false)
        assertFalse(alarms.getAlarm(1)!!.enabled)
        actions.setEnabled(42, true)
        assertEquals(listOf(1L to false), alarms.enabledChanges)
        assertEquals(clock.now + 20 * 60_000L, actions.startNap(20))
        val id = actions.startTimer(180_000L, "Tea")
        assertEquals(TimerState.RUNNING, timers.getTimer(id)!!.state)
    }
}
