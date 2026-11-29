package io.github.tweeter042.alarmclock.wear.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockLogicTest {
    private val t0 = 1_800_000_000_000L
    private val minute = 60_000L

    @Test
    fun `a timer counts down, pauses, resumes and rings`() {
        val timer = TimerLogic.create(1L, 5 * minute, t0)
        assertEquals(TimerStatus.RUNNING, timer.status)
        assertEquals(t0 + 5 * minute, timer.endAt)
        assertEquals(3 * minute, TimerLogic.remaining(timer, t0 + 2 * minute))
        assertEquals(0.4f, TimerLogic.progress(timer, t0 + 2 * minute), 0.001f)

        val paused = TimerLogic.pause(timer, t0 + 2 * minute)
        assertEquals(TimerStatus.PAUSED, paused.status)
        assertEquals(3 * minute, TimerLogic.remaining(paused, t0 + 30 * minute))

        val resumed = TimerLogic.resume(paused, t0 + 10 * minute)
        assertEquals(t0 + 13 * minute, resumed.endAt)
        assertEquals(TimerStatus.RINGING, TimerLogic.ring(resumed).status)
        assertEquals(0L, TimerLogic.remaining(TimerLogic.ring(resumed), t0))
    }

    @Test
    fun `plus one minute extends a running timer and restarts a ringing one`() {
        val timer = TimerLogic.create(1L, 5 * minute, t0)
        assertEquals(t0 + 6 * minute, TimerLogic.extend(timer, minute, t0 + minute).endAt)
        val rung = TimerLogic.ring(timer)
        val again = TimerLogic.extend(rung, minute, t0 + 7 * minute)
        assertEquals(TimerStatus.RUNNING, again.status)
        assertEquals(t0 + 8 * minute, again.endAt)
    }

    @Test
    fun `timer durations are bounded and recent ones remembered without duplicates`() {
        assertEquals(1_000L, TimerLogic.create(1L, 10L, t0).durationMillis)
        assertEquals(TimerLogic.MAX_DURATION_MILLIS, TimerLogic.create(1L, 48 * 60 * minute, t0).durationMillis)
        val recent = listOf(5 * minute, 10 * minute, 3 * minute)
        assertEquals(listOf(10 * minute, 5 * minute, 3 * minute), TimerLogic.recent(recent, 10 * minute))
        assertEquals(TimerLogic.MAX_RECENT, TimerLogic.recent(listOf(1L, 2L, 3L, 4L), 9L).size)
    }

    @Test
    fun `the stopwatch runs on elapsed time and keeps laps`() {
        var state = StopwatchLogic.start(StopwatchState(), StopwatchNow(elapsed = 1_000L, wall = t0, boot = 3))
        assertEquals(4_000L, StopwatchLogic.elapsed(state, StopwatchNow(5_000L, t0 + 999_999L, 3)))
        state = StopwatchLogic.lap(state, StopwatchNow(3_000L, t0, 3))
        state = StopwatchLogic.lap(state, StopwatchNow(7_500L, t0, 3))
        assertEquals(listOf(2_000L, 6_500L), state.laps)
        assertEquals(listOf(2_000L, 4_500L), StopwatchLogic.lapDurations(state.laps))
        state = StopwatchLogic.pause(state, StopwatchNow(9_000L, t0, 3))
        assertFalse(state.running)
        assertEquals(8_000L, StopwatchLogic.elapsed(state, StopwatchNow(99_000L, t0, 3)))
        state = StopwatchLogic.start(state, StopwatchNow(10_000L, t0, 3))
        assertEquals(9_000L, StopwatchLogic.elapsed(state, StopwatchNow(11_000L, t0, 3)))
        assertTrue(StopwatchLogic.reset().isReset)
    }

    @Test
    fun `after a reboot the stopwatch counts on from the wall clock`() {
        val state = StopwatchLogic.start(StopwatchState(accumulatedMillis = 1_000L), StopwatchNow(elapsed = 500_000L, wall = t0, boot = 3))
        // Rebooted: the elapsed clock restarted, even past the old start value.
        val afterReboot = StopwatchNow(elapsed = 600_000L, wall = t0 + 20 * minute, boot = 4)
        assertEquals(1_000L + 20 * minute, StopwatchLogic.elapsed(state, afterReboot))
    }
}
