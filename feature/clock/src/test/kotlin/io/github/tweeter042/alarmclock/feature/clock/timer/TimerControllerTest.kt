package io.github.tweeter042.alarmclock.feature.clock.timer

import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.feature.clock.notification.TimerNotifier
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAlarmEngine.Call
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeTimerRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerControllerTest {
    private var now = 10_000_000L
    private val repo = FakeTimerRepository()
    private val engine = FakeAlarmEngine()
    private val notifier = RecordingNotifier()
    private val controller = TimerController(repo, engine, notifier) { now }

    private class RecordingNotifier : TimerNotifier {
        val shown = mutableListOf<TimerModel>()
        val cancelled = mutableListOf<Long>()
        override suspend fun show(timer: TimerModel) {
            shown += timer
        }
        override suspend fun cancel(timerId: Long) {
            cancelled += timerId
        }
    }

    private suspend fun timer(id: Long) = repo.getTimer(id)!!

    @Test
    fun startingANewTimerSavesItRunningAndSchedulesItsEnd() = runTest {
        val id = controller.create(300_000, "Tea")!!
        val saved = timer(id)
        assertEquals(TimerState.RUNNING, saved.state)
        assertEquals(now + 300_000, saved.endAt)
        assertEquals("Tea", saved.label)
        assertEquals(listOf(Call.Schedule(id, now + 300_000)), engine.calls)
        assertEquals(saved, notifier.shown.single())
    }

    @Test
    fun invalidLengthsCreateNothing() = runTest {
        assertNull(controller.create(0))
        assertTrue(repo.timersState.value.isEmpty())
        assertTrue(engine.calls.isEmpty())
    }

    @Test
    fun pauseCancelsTheAlarmAndResumeReschedulesIt() = runTest {
        val id = controller.create(300_000)!!
        now += 100_000
        controller.pause(id)
        assertEquals(TimerState.PAUSED, timer(id).state)
        assertEquals(200_000, timer(id).remainingMs)
        assertEquals(Call.Cancel(id), engine.calls.last())

        now += 1_000_000
        controller.start(id)
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertEquals(now + 200_000, timer(id).endAt)
        assertEquals(Call.Schedule(id, now + 200_000), engine.calls.last())
    }

    @Test
    fun toggleAlternatesBetweenPauseAndResume() = runTest {
        val id = controller.create(60_000, start = false)!!
        assertTrue(engine.calls.isEmpty())
        controller.toggle(id)
        assertEquals(TimerState.RUNNING, timer(id).state)
        controller.toggle(id)
        assertEquals(TimerState.PAUSED, timer(id).state)
        assertEquals(listOf(Call.Schedule(id, now + 60_000), Call.Cancel(id)), engine.calls)
    }

    @Test
    fun addMinuteMovesTheScheduledEnd() = runTest {
        val id = controller.create(60_000)!!
        controller.addMinute(id)
        assertEquals(now + 120_000, timer(id).endAt)
        assertEquals(Call.Schedule(id, now + 120_000), engine.calls.last())
    }

    @Test
    fun stoppingARingingTimerCancelsTheRingAndResetsIt() = runTest {
        val id = repo.upsert(TimerModel(durationMs = 60_000, state = TimerState.RINGING, endAt = now - 5_000, remainingMs = 0))
        controller.reset(id)
        assertEquals(TimerState.IDLE, timer(id).state)
        assertEquals(60_000, timer(id).remainingMs)
        assertEquals(listOf(Call.Cancel(id)), engine.calls)
        // The notification (none for an idle timer) is updated.
        assertEquals(TimerState.IDLE, notifier.shown.last().state)
    }

    @Test
    fun anotherMinuteOnARingingTimerStopsTheRingAndRunsAgain() = runTest {
        val id = repo.upsert(TimerModel(durationMs = 60_000, state = TimerState.RINGING, endAt = now - 5_000, remainingMs = 0))
        controller.addMinute(id)
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertEquals(listOf(Call.Cancel(id), Call.Schedule(id, now + 60_000)), engine.calls)
    }

    @Test
    fun deleteCancelsAndRestoreBringsTheTimerBack() = runTest {
        val id = controller.create(300_000, "Pasta")!!
        now += 60_000
        val deleted = controller.delete(id)!!
        assertNull(repo.getTimer(id))
        assertEquals(Call.Cancel(id), engine.calls.last())
        assertEquals(id, notifier.cancelled.single())

        now += 30_000
        val restored = controller.restore(deleted)
        assertEquals(id, restored)
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertEquals(deleted.endAt, timer(id).endAt)
        assertEquals(Call.Schedule(id, deleted.endAt!!), engine.calls.last())
    }

    @Test
    fun aTimerThatWouldHaveEndedWhileDeletedComesBackReset() = runTest {
        val id = controller.create(60_000)!!
        val deleted = controller.delete(id)!!
        now += 120_000
        controller.restore(deleted)
        assertEquals(TimerState.IDLE, timer(id).state)
        assertEquals(Call.Cancel(id), engine.calls.last())
    }

    @Test
    fun actionsThatDoNotApplyChangeNothing() = runTest {
        val id = controller.create(60_000, start = false)!!
        controller.pause(id)
        controller.addMinute(id)
        assertTrue(engine.calls.isEmpty())
        assertEquals(TimerState.IDLE, timer(id).state)
        assertNull(controller.start(999))
        assertNull(controller.delete(999))
    }

    @Test
    fun renameKeepsTheTimerRunning() = runTest {
        val id = controller.create(60_000)!!
        controller.rename(id, "  Eggs  ")
        assertEquals("Eggs", timer(id).label)
        assertEquals(1, engine.calls.size)
    }

    @Test
    fun aFailedScheduleAsksTheEngineToRepair() = runTest {
        engine.failSchedule = true
        val id = controller.create(60_000)!!
        // The timer is saved RUNNING: the engine's repair registers it from the repository.
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertEquals(1, engine.reschedules)
    }
}
