package io.github.tweeter042.alarmclock.wear.ongoing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WatchNotificationsTest {

    /** The untagged notifications the watch posts besides its rings. */
    private val others = setOf(
        WatchNotifications.ID_RING_STARTING,
        WatchNotifications.ID_SMART_WAKE,
        WatchNotifications.ID_TIMERS,
        WatchNotifications.ID_STOPWATCH,
        WatchNotifications.ID_SNOOZED,
        WatchNotifications.ID_NAP,
        WatchNotifications.ID_TEST,
    )

    @Test
    fun `a ring never takes the id of the snoozed, timer, stopwatch, nap, smart-wake or test notification`() {
        // Rings 1–6 after install used to be 4102–4107: the ring card replaced those notifications
        // and took them along when it ended (e.g. "Snoozed until …" of a snoozed 4th ring).
        (1L..5_000L).forEach { seq ->
            assertFalse("ring $seq", WatchNotifications.ringId(seq) in others)
        }
        // And those seven are all different from each other.
        assertEquals(7, others.size)
    }

    @Test
    fun `ring ids are stable per ring and repeat only every thousand rings`() {
        assertEquals(WatchNotifications.ringId(4L), WatchNotifications.ringId(4L))
        assertEquals(WatchNotifications.ringId(4L), WatchNotifications.ringId(1_004L))
        assertFalse(WatchNotifications.ringId(4L) == WatchNotifications.ringId(5L))
    }
}
