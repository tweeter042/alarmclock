package io.github.tweeter042.alarmclock.feature.clock.remote

import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.feature.clock.notification.TimerNotifier
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchController
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAlarmEngine.Call
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeStopwatchRepository
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeTimerRepository
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerController
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The watch's requests for phone timers go through the same TimerController as the timer screen:
 * the repository, the alarm engine and the notification change exactly as for a button press.
 */
class ClockRemoteControlTest {
    private var now = 10_000_000L
    private val minute = 60_000L
    private val repo = FakeTimerRepository()
    private val engine = FakeAlarmEngine()
    private val shown = mutableListOf<TimerModel>()
    private val cancelled = mutableListOf<Long>()
    private val notifier = object : TimerNotifier {
        override suspend fun show(timer: TimerModel) {
            shown += timer
        }

        override suspend fun cancel(timerId: Long) {
            cancelled += timerId
        }
    }
    private var engineReady = true
    private val stopwatch = FakeStopwatchRepository()
    private val control = ClockRemoteControl(
        timers = repo,
        newTimerController = { if (engineReady) TimerController(repo, engine, notifier) { now } else null },
        newStopwatchController = { StopwatchController(stopwatch) { now } },
    )

    /** The phone's own controller: how the timer screen creates a timer. */
    private val screen = TimerController(repo, engine) { now }

    private suspend fun timer(id: Long) = repo.getTimer(id)!!

    private suspend fun running(length: Long = 5 * minute): Long = screen.create(length, "Tea")!!.also { engine.calls.clear() }

    @Test
    fun pauseAndResumeFromTheWatchCancelAndRescheduleTheAlarm() = runTest {
        val id = running()
        now += minute
        assertTrue(control.applyTimerAction(id, RemoteTimerAction.PAUSE))
        assertEquals(TimerState.PAUSED, timer(id).state)
        assertEquals(4 * minute, timer(id).remainingMs)
        assertEquals(listOf(Call.Cancel(id)), engine.calls)
        assertEquals(TimerState.PAUSED, shown.last().state)

        now += 10 * minute
        assertTrue(control.applyTimerAction(id, RemoteTimerAction.RESUME))
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertEquals(Call.Schedule(id, now + 4 * minute), engine.calls.last())
        assertFalse("already running: nothing to do", control.applyTimerAction(id, RemoteTimerAction.RESUME))
    }

    @Test
    fun plusOneMinuteAndResetWorkLikeTheirButtons() = runTest {
        val id = running()
        assertTrue(control.applyTimerAction(id, RemoteTimerAction.ADD_MINUTE))
        assertEquals(now + 6 * minute, timer(id).endAt)
        assertEquals(Call.Schedule(id, now + 6 * minute), engine.calls.last())

        assertTrue(control.applyTimerAction(id, RemoteTimerAction.RESET))
        assertEquals(TimerState.IDLE, timer(id).state)
        assertEquals(5 * minute, timer(id).remainingMs)
        assertEquals(Call.Cancel(id), engine.calls.last())
        assertFalse("an idle timer gets no extra minute", control.applyTimerAction(id, RemoteTimerAction.ADD_MINUTE))
    }

    @Test
    fun stopOnlyStopsARingingTimer() = runTest {
        val id = running()
        assertFalse("still running: a late Stop must not reset it", control.applyTimerAction(id, RemoteTimerAction.STOP))
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertTrue(engine.calls.isEmpty())

        // The engine rang it.
        repo.upsert(timer(id).copy(state = TimerState.RINGING, remainingMs = 0))
        assertTrue(control.applyTimerAction(id, RemoteTimerAction.STOP))
        assertEquals(TimerState.IDLE, timer(id).state)
        assertEquals("the ring stops", listOf(Call.Cancel(id)), engine.calls)
    }

    @Test
    fun aRingingTimerGetsAnotherMinuteFromTheWatch() = runTest {
        val id = running()
        repo.upsert(timer(id).copy(state = TimerState.RINGING, remainingMs = 0))
        assertTrue(control.applyTimerAction(id, RemoteTimerAction.ADD_MINUTE))
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertEquals(now + minute, timer(id).endAt)
        assertEquals("the ring stops, then the new end is scheduled", listOf(Call.Cancel(id), Call.Schedule(id, now + minute)), engine.calls)
    }

    @Test
    fun deleteRemovesTheTimerItsAlarmAndItsNotification() = runTest {
        val id = running()
        assertTrue(control.applyTimerAction(id, RemoteTimerAction.DELETE))
        assertNull(repo.getTimer(id))
        assertEquals(listOf(Call.Cancel(id)), engine.calls)
        assertEquals(listOf(id), cancelled)
        assertFalse("gone", control.applyTimerAction(id, RemoteTimerAction.DELETE))
    }

    @Test
    fun requestsForUnknownTimersOrBeforeTheEngineExistsChangeNothing() = runTest {
        RemoteTimerAction.entries.forEach { assertFalse(control.applyTimerAction(42, it)) }
        val id = running()
        engineReady = false
        val fresh = ClockRemoteControl(repo, { if (engineReady) TimerController(repo, engine, notifier) { now } else null }, { StopwatchController(stopwatch) { now } })
        assertFalse(fresh.applyTimerAction(id, RemoteTimerAction.PAUSE))
        assertEquals(TimerState.RUNNING, timer(id).state)
    }

    @Test
    fun failuresAreReportedNotThrown() = runTest {
        val id = running()
        repo.failUpserts = true
        assertFalse(control.applyTimerAction(id, RemoteTimerAction.PAUSE))
    }

    @Test
    fun theWatchStopwatchReplacesAnOlderPhoneStopwatch() = runTest {
        stopwatch.stateFlow.value = StopwatchState(running = true, startedAt = now - 5_000, updatedAt = now - 5_000)
        val lapOnWatch = StopwatchState(running = true, startedAt = now - 5_000, laps = listOf(4_000), updatedAt = now - 1_000)
        assertTrue(control.adoptStopwatch(lapOnWatch))
        assertEquals(lapOnWatch, stopwatch.current())
        assertFalse(control.adoptStopwatch(lapOnWatch.copy(laps = emptyList(), updatedAt = now - 2_000)))
        assertEquals(lapOnWatch, stopwatch.current())
    }
}
