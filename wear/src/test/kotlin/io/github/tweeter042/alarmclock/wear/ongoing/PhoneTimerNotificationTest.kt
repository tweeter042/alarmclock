package io.github.tweeter042.alarmclock.wear.ongoing

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.data.PhoneContact
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.RingBook
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.WatchRing
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A phone timer that is up: one notification on the watch (one vibration from its channel), Stop and +1 min. */
@RunWith(AndroidJUnit4::class)
// A plain Application: the app's own would start its graph (and DataStore) in the background.
@Config(sdk = [35], application = Application::class)
class PhoneTimerNotificationTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifier = OngoingNotifier(context)

    private val pasta = WearTimer(id = 7, label = "Pasta", durationMillis = 600_000, state = WearTimerState.RINGING, endAt = Fixtures.NOW, remainingMillis = 0, createdAt = 1)

    private fun state(vararg timers: WearTimer, reachable: Boolean? = true) =
        WatchState(phoneTimers = WearTimersPayload(timers.toList(), Fixtures.NOW), phone = PhoneContact(reachable = reachable))

    private fun phoneTimerNotifications() = manager.activeNotifications.filter { it.tag == WatchNotifications.TAG_PHONE_TIMER }

    @Before
    fun allowed() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WatchNotifications.createChannels(context)
    }

    @Test
    fun `a phone timer that is up gets one notification with Stop and +1 min`() {
        notifier.refresh(state(pasta, pasta.copy(id = 8, label = "", state = WearTimerState.RUNNING, endAt = Fixtures.NOW + 60_000)))
        val posted = phoneTimerNotifications().single()
        val notification = posted.notification
        assertEquals(WatchNotifications.CHANNEL_PHONE_TIMERS, notification.channelId)
        assertEquals("Pasta on your phone", notification.extras.getCharSequence("android.text").toString())
        assertEquals(listOf("Stop", "+1 min"), notification.actions.map { it.title.toString() })
        assertTrue("updates never vibrate again", notification.flags and android.app.Notification.FLAG_ONLY_ALERT_ONCE != 0)

        // The channel buzzes once and makes no sound (the phone rings).
        val channel = manager.getNotificationChannel(WatchNotifications.CHANNEL_PHONE_TIMERS)
        assertTrue(channel.shouldVibrate())
        assertArrayEquals(WatchNotifications.PHONE_TIMER_VIBRATION, channel.vibrationPattern)
        assertNull(channel.sound)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
    }

    @Test
    fun `the notification goes once the phone timer is stopped, or the phone is out of reach`() {
        notifier.refresh(state(pasta))
        assertEquals(1, phoneTimerNotifications().size)
        notifier.refresh(state(pasta.copy(state = WearTimerState.IDLE, endAt = null, remainingMillis = 600_000)))
        assertTrue(phoneTimerNotifications().isEmpty())

        notifier.refresh(state(pasta))
        notifier.refresh(state(pasta, reachable = false))
        assertTrue(phoneTimerNotifications().isEmpty())
    }

    @Test
    fun `no second alert for a phone timer the watch rings itself`() {
        val ring = WatchRing(seq = 1, key = RingKey(RingKind.TIMER, 7, Fixtures.NOW), ringId = "t7", origin = RingOrigin.PHONE, startedAt = Fixtures.NOW)
        notifier.refresh(state(pasta).copy(rings = RingBook(active = listOf(ring))))
        assertTrue(phoneTimerNotifications().isEmpty())
    }
}
