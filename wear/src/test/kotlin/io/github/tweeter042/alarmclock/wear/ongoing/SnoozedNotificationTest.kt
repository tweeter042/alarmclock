package io.github.tweeter042.alarmclock.wear.ongoing

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.RingBook
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.RingPhase
import io.github.tweeter042.alarmclock.wear.ring.WatchRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** "Snoozed until …": Dismiss only for a ring without missions (they cannot be skipped from a notification). */
@RunWith(AndroidJUnit4::class)
// A plain Application: the app's own would start its graph (and DataStore) in the background.
@Config(sdk = [35], application = Application::class)
class SnoozedNotificationTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifier = OngoingNotifier(context)
    private val occurrence = Fixtures.tomorrowAt(6, 30)

    private fun snoozed(missions: List<MissionType>) = WatchState(
        rings = RingBook(
            active = listOf(
                WatchRing(
                    seq = 4,
                    key = RingKey.alarm(1L, occurrence),
                    origin = RingOrigin.SCHEDULE,
                    label = "Work",
                    missions = missions,
                    startedAt = occurrence,
                    phase = RingPhase.SNOOZED,
                    snoozedUntil = occurrence + 10 * Fixtures.MINUTE,
                    snoozedAt = occurrence,
                ),
            ),
        ),
    )

    private fun snoozedNotification() = manager.activeNotifications.single { it.id == WatchNotifications.ID_SNOOZED && it.tag == null }.notification

    @Before
    fun allowed() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WatchNotifications.createChannels(context)
    }

    @Test
    fun `a snoozed ring without missions can be dismissed from its notification`() {
        notifier.refresh(snoozed(missions = emptyList()))
        assertEquals(listOf("Dismiss"), snoozedNotification().actions.map { it.title.toString() })
    }

    @Test
    fun `a snoozed ring with a mission offers no Dismiss`() {
        notifier.refresh(snoozed(missions = listOf(MissionType.MATH)))
        val notification = snoozedNotification()
        assertEquals("Work", notification.extras.getCharSequence("android.title").toString())
        assertTrue(notification.actions.isNullOrEmpty())
    }
}
