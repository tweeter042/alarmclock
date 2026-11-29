package io.github.tweeter042.alarmclock.feature.clock.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.clock.testing.TestClockApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestClockApplication::class)
class ClockNotificationsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("Asia/Bangkok")
    private val factory = ClockNotificationFactory(context, UiFormatters.from(context, RegionSettings(timeFormat = TimeFormatPref.H24)), zone)

    /** 29 Nov 2026 19:40 in Bangkok. */
    private val now = 1_795_956_000_000L
    private val running = TimerModel(id = 3, label = "Tea", durationMs = 300_000, state = TimerState.RUNNING, endAt = now + 120_000, remainingMs = 120_000, createdAt = 5)

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    private fun Notification.actionTitles() = actions.orEmpty().map { it.title.toString() }

    @Test
    fun runningTimerCountsDownWithTheSystemChronometer() {
        val n = factory.timer(running, now)!!
        assertEquals(ClockChannels.TIMERS, n.channelId)
        assertEquals(DsR.drawable.ds_ic_notification, n.smallIcon.resId)
        assertEquals("Tea", n.title())
        assertEquals("Ends at 19:42", n.text())
        assertEquals(now + 120_000, n.`when`)
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        // It disappears by itself when the timer ends (the ring notification takes over).
        assertEquals(120_000, n.timeoutAfter)
        assertEquals(listOf("Pause", "+1 min", "Stop"), n.actionTitles())
    }

    @Test
    fun timerButtonsReachTheReceiverWithTheTimerId() {
        val n = factory.timer(running, now)!!
        val expected = listOf(TimerActionReceiver.ACTION_PAUSE, TimerActionReceiver.ACTION_ADD_MINUTE, TimerActionReceiver.ACTION_STOP)
        n.actions.forEachIndexed { index, action ->
            val intent = shadowOf(action.actionIntent).savedIntent
            assertEquals(TimerActionReceiver::class.java.name, intent.component?.className)
            assertEquals(expected[index], intent.action)
            assertEquals(3L, TimerActionReceiver.timerIdOf(intent))
        }
        val open = shadowOf(n.contentIntent).savedIntent
        assertEquals(MainIntents.ROUTE_TIMER, open.getStringExtra(MainIntents.EXTRA_OPEN_ROUTE))
    }

    @Test
    fun pausedTimerCanBeResumedOrStopped() {
        val paused = running.copy(state = TimerState.PAUSED, endAt = null, remainingMs = 61_000)
        val n = factory.timer(paused, now)!!
        assertEquals("Paused · 01:01 left", n.text())
        assertFalse(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertFalse(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(listOf("Resume", "Stop"), n.actionTitles())
    }

    @Test
    fun unnamedTimersAreCalledByTheirLength() {
        assertEquals("5 min timer", factory.timer(running.copy(label = ""), now)!!.title())
    }

    @Test
    fun idleRingingAndEndedTimersShowNothing() {
        assertNull(factory.timer(running.copy(state = TimerState.IDLE, endAt = null), now))
        assertNull(factory.timer(running.copy(state = TimerState.RINGING), now))
        assertNull(factory.timer(running, now + 120_000))
    }

    @Test
    fun runningStopwatchCountsUp() {
        val state = StopwatchState(running = true, startedAt = now - 5_000, accumulatedMs = 60_000, laps = listOf(20_000, 40_000))
        val n = factory.stopwatch(state, now)!!
        assertEquals(ClockChannels.STOPWATCH, n.channelId)
        assertEquals("Stopwatch", n.title())
        assertEquals("2 laps", n.text())
        assertEquals(now - 65_000, n.`when`)
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(listOf("Pause", "Lap"), n.actionTitles())
        assertEquals(StopwatchActionReceiver.ACTION_LAP, shadowOf(n.actions[1].actionIntent).savedIntent.action)
        assertEquals(MainIntents.ROUTE_STOPWATCH, shadowOf(n.contentIntent).savedIntent.getStringExtra(MainIntents.EXTRA_OPEN_ROUTE))
    }

    @Test
    fun pausedStopwatchShowsItsTimeAndResetStopwatchNothing() {
        val n = factory.stopwatch(StopwatchState(accumulatedMs = 5_230), now)!!
        assertEquals("Paused at 00:05.23", n.text())
        assertEquals(listOf("Resume", "Reset"), n.actionTitles())
        assertNull(factory.stopwatch(StopwatchState(), now))
    }

    @Test
    fun channelsAreSilent() {
        ClockChannels.ensure(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        listOf(ClockChannels.TIMERS, ClockChannels.STOPWATCH).forEach { id ->
            val channel = manager.getNotificationChannel(id)
            assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
            assertNull(channel.sound)
        }
    }

    @Test
    fun posterNeedsTheNotificationPermission() {
        val graph = (context as TestClockApplication).graph
        val poster = NotificationPoster(context, graph.settings)
        val manager = shadowOf(context.getSystemService(NotificationManager::class.java))
        poster.post(ClockChannels.TAG_TIMER, 1, factory.timer(running, now)!!)
        assertEquals(0, manager.size())
        shadowOf(context as android.app.Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        poster.post(ClockChannels.TAG_TIMER, 1, factory.timer(running, now)!!)
        assertEquals(1, manager.size())
        poster.cancel(ClockChannels.TAG_TIMER, 1)
        assertEquals(0, manager.size())
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestClockApplication::class, qualifiers = "th")
class ClockNotificationsThaiTest {
    @Test
    fun buttonsAndTextsAreThai() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val factory = ClockNotificationFactory(context, UiFormatters.from(context, RegionSettings(timeFormat = TimeFormatPref.H24)), ZoneId.of("Asia/Bangkok"))
        val now = 1_795_956_000_000L
        val timer = TimerModel(id = 1, durationMs = 600_000, state = TimerState.RUNNING, endAt = now + 600_000, remainingMs = 600_000)
        val n = factory.timer(timer, now)!!
        assertEquals("ตัวจับเวลา 10 นาที", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("หมดเวลาตอน 19:50", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("หยุดชั่วคราว", "+1 นาที", "หยุด"), n.actions.map { it.title.toString() })
    }
}
