package io.github.tweeter042.alarmclock.feature.clock.notification

import android.Manifest
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAlarmEngine.Call
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.clock.testing.TestClockApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Notification buttons go through the controllers: repository, engine and notification stay in sync. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestClockApplication::class)
class ActionReceiverTest {
    private val app: TestClockApplication = ApplicationProvider.getApplicationContext()
    private val graph = FakeAppGraph()
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val timerNotificationId = ClockChannels.timerNotificationId(4)

    @Before
    fun setUp() {
        app.graph = graph
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun runningTimer(): TimerModel {
        val endAt = System.currentTimeMillis() + 50_000
        runBlocking { graph.timers.upsert(TimerModel(id = 4, durationMs = 60_000, state = TimerState.RUNNING, endAt = endAt, remainingMs = 50_000, createdAt = 1)) }
        return runBlocking { graph.timers.getTimer(4)!! }
    }

    private fun receive(action: String, timerId: Long = 4) = TimerActionReceiver().onReceive(app, TimerActionReceiver.intent(app, action, timerId))

    private fun timer() = runBlocking { graph.timers.getTimer(4) }

    @Test
    fun pausePausesTheTimerCancelsTheAlarmAndShowsThePausedNotification() {
        runningTimer()
        receive(TimerActionReceiver.ACTION_PAUSE)
        assertEquals(TimerState.PAUSED, timer()!!.state)
        assertEquals(listOf(Call.Cancel(4)), graph.engine.calls)
        val shown = notifications.getNotification(ClockChannels.TAG_TIMER, timerNotificationId)
        assertNotNull(shown)
        assertEquals(listOf("Resume", "Stop"), shown.actions.map { it.title.toString() })
    }

    @Test
    fun resumeSchedulesTheNewEnd() {
        runBlocking { graph.timers.upsert(TimerModel(id = 4, durationMs = 60_000, state = TimerState.PAUSED, remainingMs = 30_000, createdAt = 1)) }
        receive(TimerActionReceiver.ACTION_RESUME)
        val resumed = timer()!!
        assertEquals(TimerState.RUNNING, resumed.state)
        assertEquals(listOf(Call.Schedule(4, resumed.endAt!!)), graph.engine.calls)
        assertTrue(notifications.getNotification(ClockChannels.TAG_TIMER, timerNotificationId).flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    fun addMinuteExtendsTheTimer() {
        val before = runningTimer()
        receive(TimerActionReceiver.ACTION_ADD_MINUTE)
        assertTrue(timer()!!.endAt!! >= before.endAt!! + 59_000)
        assertTrue(graph.engine.calls.single() is Call.Schedule)
    }

    @Test
    fun stopResetsTheTimerAndRemovesTheNotification() {
        runningTimer()
        receive(TimerActionReceiver.ACTION_PAUSE)
        receive(TimerActionReceiver.ACTION_STOP)
        assertEquals(TimerState.IDLE, timer()!!.state)
        assertNull(notifications.getNotification(ClockChannels.TAG_TIMER, timerNotificationId))
    }

    @Test
    fun unknownActionsAndTimersAreIgnored() {
        runningTimer()
        TimerActionReceiver().onReceive(app, TimerActionReceiver.intent(app, "nonsense", 4))
        receive(TimerActionReceiver.ACTION_PAUSE, timerId = 99)
        TimerActionReceiver().onReceive(app, android.content.Intent(TimerActionReceiver.ACTION_PAUSE))
        assertEquals(TimerState.RUNNING, timer()!!.state)
        assertTrue(graph.engine.calls.isEmpty())
    }

    @Test
    fun stopwatchButtons() {
        StopwatchActionReceiver().onReceive(app, StopwatchActionReceiver.intent(app, StopwatchActionReceiver.ACTION_RESUME))
        assertTrue(graph.stopwatch.stateFlow.value.running)
        StopwatchActionReceiver().onReceive(app, StopwatchActionReceiver.intent(app, StopwatchActionReceiver.ACTION_LAP))
        assertEquals(1, graph.stopwatch.stateFlow.value.laps.size)
        assertNotNull(notifications.getNotification(ClockChannels.TAG_STOPWATCH, ClockChannels.STOPWATCH_ID))
        StopwatchActionReceiver().onReceive(app, StopwatchActionReceiver.intent(app, StopwatchActionReceiver.ACTION_PAUSE))
        assertTrue(!graph.stopwatch.stateFlow.value.running)
        StopwatchActionReceiver().onReceive(app, StopwatchActionReceiver.intent(app, StopwatchActionReceiver.ACTION_RESET))
        // Reset, stamped with the time of the reset (the watch takes over the newer stopwatch).
        assertEquals(StopwatchState(), graph.stopwatch.stateFlow.value.copy(updatedAt = 0L))
        assertTrue(graph.stopwatch.stateFlow.value.updatedAt > 0L)
        assertNull(notifications.getNotification(ClockChannels.TAG_STOPWATCH, ClockChannels.STOPWATCH_ID))
    }

    @Test
    fun syncShowsChangesMadeElsewhere() {
        val job = ClockNotificationSync(app, graph).start()
        try {
            // The engine gave a ringing timer another minute: it runs again, so it needs its notification.
            val endAt = System.currentTimeMillis() + 60_000
            runBlocking { graph.timers.upsert(TimerModel(id = 4, durationMs = 60_000, state = TimerState.RUNNING, endAt = endAt, remainingMs = 60_000, createdAt = 1)) }
            assertNotNull(notifications.getNotification(ClockChannels.TAG_TIMER, timerNotificationId))
            // The engine rang it: the ongoing notification goes away.
            runBlocking { graph.timers.upsert(timer()!!.copy(state = TimerState.RINGING, remainingMs = 0)) }
            assertNull(notifications.getNotification(ClockChannels.TAG_TIMER, timerNotificationId))
            // Another component started the stopwatch.
            graph.stopwatch.stateFlow.value = StopwatchState(running = true, startedAt = System.currentTimeMillis())
            assertNotNull(notifications.getNotification(ClockChannels.TAG_STOPWATCH, ClockChannels.STOPWATCH_ID))
            // A deleted timer loses its notification.
            runBlocking { graph.timers.upsert(timer()!!.copy(state = TimerState.PAUSED, remainingMs = 30_000)) }
            assertNotNull(notifications.getNotification(ClockChannels.TAG_TIMER, timerNotificationId))
            runBlocking { graph.timers.delete(4) }
            assertNull(notifications.getNotification(ClockChannels.TAG_TIMER, timerNotificationId))
        } finally {
            job.cancel()
        }
    }

    @Test
    fun syncSignatures() {
        val now = 1_000L
        val running = TimerModel(id = 1, durationMs = 60_000, state = TimerState.RUNNING, endAt = 50_000)
        assertNotNull(ClockNotificationSync.timerSignature(running, now))
        assertNull(ClockNotificationSync.timerSignature(running, 60_000))
        assertNull(ClockNotificationSync.timerSignature(running.copy(state = TimerState.IDLE), now))
        assertTrue(ClockNotificationSync.timerSignature(running, now) != ClockNotificationSync.timerSignature(running.copy(endAt = 70_000), now))
        assertNull(ClockNotificationSync.stopwatchSignature(StopwatchState()))
        assertNotNull(ClockNotificationSync.stopwatchSignature(StopwatchState(accumulatedMs = 5)))
    }
}
