package io.github.tweeter042.alarmclock.feature.clock.timer

import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerEngineOp.Cancel
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerEngineOp.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerTransitionsTest {
    private val now = 1_000_000L
    private val fiveMinutes = 5 * 60_000L
    private val idle = TimerModel(id = 7, durationMs = fiveMinutes)
    private val running = idle.copy(state = TimerState.RUNNING, endAt = now + 120_000, remainingMs = 120_000)

    @Test
    fun createStartsRunningOrIdle() {
        val started = TimerTransitions.create(fiveMinutes, "  Tea ", now, start = true)!!
        assertEquals(TimerState.RUNNING, started.state)
        assertEquals(now + fiveMinutes, started.endAt)
        assertEquals("Tea", started.label)
        assertEquals(now, started.createdAt)
        val ready = TimerTransitions.create(fiveMinutes, "", now, start = false)!!
        assertEquals(TimerState.IDLE, ready.state)
        assertNull(ready.endAt)
        assertEquals(fiveMinutes, ready.remainingMs)
    }

    @Test
    fun createRejectsLengthsOutsideTheKeypadRange() {
        assertNull(TimerTransitions.create(0, "", now, start = true))
        assertNull(TimerTransitions.create(999, "", now, start = true))
        assertNull(TimerTransitions.create(TimerTransitions.MAX_DURATION_MS + 1000, "", now, start = true))
        assertTrue(TimerTransitions.create(TimerTransitions.MAX_DURATION_MS, "", now, start = true) != null)
    }

    @Test
    fun startRunsForWhatIsLeft() {
        val started = TimerTransitions.start(idle, now)!!
        assertEquals(TimerState.RUNNING, started.state)
        assertEquals(now + fiveMinutes, started.endAt)
        val paused = idle.copy(state = TimerState.PAUSED, remainingMs = 42_000)
        assertEquals(now + 42_000, TimerTransitions.start(paused, now)!!.endAt)
        // Running or ringing timers cannot be started again.
        assertNull(TimerTransitions.start(running, now))
        assertNull(TimerTransitions.start(idle.copy(state = TimerState.RINGING), now))
    }

    @Test
    fun pauseKeepsTheRemainingTime() {
        val paused = TimerTransitions.pause(running, now + 20_000)!!
        assertEquals(TimerState.PAUSED, paused.state)
        assertNull(paused.endAt)
        assertEquals(100_000, paused.remainingMs)
        // Paused after the end (the engine has not rung yet): nothing negative.
        assertEquals(0, TimerTransitions.pause(running, now + 500_000)!!.remainingMs)
        assertNull(TimerTransitions.pause(idle, now))
    }

    @Test
    fun pauseThenResumeEndsLater() {
        val paused = TimerTransitions.pause(running, now + 30_000)!!
        val resumed = TimerTransitions.start(paused, now + 90_000)!!
        assertEquals(now + 90_000 + 90_000, resumed.endAt)
    }

    @Test
    fun resetGoesBackToTheFullLengthFromAnyState() {
        listOf(running, idle.copy(state = TimerState.PAUSED, remainingMs = 3), idle.copy(state = TimerState.RINGING, endAt = now, remainingMs = 0)).forEach {
            val reset = TimerTransitions.reset(it)
            assertEquals(TimerState.IDLE, reset.state)
            assertNull(reset.endAt)
            assertEquals(fiveMinutes, reset.remainingMs)
        }
    }

    @Test
    fun addMinuteDependsOnTheState() {
        assertEquals(running.endAt!! + 60_000, TimerTransitions.addMinute(running, now)!!.endAt)
        val paused = idle.copy(state = TimerState.PAUSED, remainingMs = 10_000)
        assertEquals(70_000, TimerTransitions.addMinute(paused, now)!!.remainingMs)
        val ringing = idle.copy(state = TimerState.RINGING, endAt = now - 5_000, remainingMs = 0)
        val again = TimerTransitions.addMinute(ringing, now)!!
        assertEquals(TimerState.RUNNING, again.state)
        assertEquals(now + 60_000, again.endAt)
        assertNull(TimerTransitions.addMinute(idle, now))
        // Never beyond what the keypad can type.
        val long = running.copy(endAt = now + TimerTransitions.MAX_DURATION_MS)
        assertEquals(now + TimerTransitions.MAX_DURATION_MS, TimerTransitions.addMinute(long, now)!!.endAt)
    }

    @Test
    fun remainingOvertimeAndProgress() {
        assertEquals(120_000, TimerTransitions.remaining(running, now))
        assertEquals(0, TimerTransitions.remaining(running, now + 999_999))
        assertEquals(0.4f, TimerTransitions.progress(running, now), 0.0001f)
        assertEquals(1f, TimerTransitions.progress(idle, now), 0.0001f)
        // After "+1 min" a timer can have more time left than its length: the ring stays full.
        val extended = running.copy(endAt = now + fiveMinutes + 60_000)
        assertEquals(1f, TimerTransitions.progress(extended, now), 0.0001f)
        val ringing = idle.copy(state = TimerState.RINGING, endAt = now - 12_500, remainingMs = 0)
        assertEquals(12_500, TimerTransitions.overtime(ringing, now))
        assertEquals(0, TimerTransitions.overtime(running, now))
        assertEquals(0f, TimerTransitions.progress(ringing, now), 0.0001f)
    }

    @Test
    fun engineIsScheduledForEveryNewEnd() {
        assertEquals(listOf(Schedule(running.endAt!!)), TimerTransitions.engineOps(null, running))
        assertEquals(listOf(Schedule(running.endAt!!)), TimerTransitions.engineOps(idle, running))
        val later = running.copy(endAt = running.endAt!! + 60_000)
        assertEquals(listOf(Schedule(later.endAt!!)), TimerTransitions.engineOps(running, later))
        // Renaming a running timer does not touch the alarm.
        assertEquals(emptyList<TimerEngineOp>(), TimerTransitions.engineOps(running, running.copy(label = "Pasta")))
    }

    @Test
    fun engineIsCancelledWhenATimerStops() {
        val paused = TimerTransitions.pause(running, now)!!
        assertEquals(listOf(Cancel), TimerTransitions.engineOps(running, paused))
        assertEquals(listOf(Cancel), TimerTransitions.engineOps(running, TimerTransitions.reset(running)))
        val ringing = idle.copy(state = TimerState.RINGING, endAt = now, remainingMs = 0)
        assertEquals(listOf(Cancel), TimerTransitions.engineOps(ringing, TimerTransitions.reset(ringing)))
        assertEquals(listOf(Cancel), TimerTransitions.engineOps(running, null))
        assertEquals(listOf(Cancel), TimerTransitions.engineOps(idle, null))
        // Idle or paused timers have nothing scheduled.
        assertEquals(emptyList<TimerEngineOp>(), TimerTransitions.engineOps(paused, TimerTransitions.reset(paused)))
        assertEquals(emptyList<TimerEngineOp>(), TimerTransitions.engineOps(null, idle))
    }

    @Test
    fun aRingingTimerGivenAnotherMinuteIsCancelledThenScheduled() {
        val ringing = idle.copy(state = TimerState.RINGING, endAt = now, remainingMs = 0)
        val again = TimerTransitions.addMinute(ringing, now)!!
        assertEquals(listOf(Cancel, Schedule(now + 60_000)), TimerTransitions.engineOps(ringing, again))
    }
}
