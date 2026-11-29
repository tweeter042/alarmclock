package io.github.tweeter042.alarmclock.wear.sync

import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import io.github.tweeter042.alarmclock.wear.data.LocalNap
import io.github.tweeter042.alarmclock.wear.data.NextAlarms
import io.github.tweeter042.alarmclock.wear.data.TileFocus
import io.github.tweeter042.alarmclock.wear.data.WatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadReducerTest {
    private val now = Fixtures.NOW

    @Test
    fun `the phone's alarms replace the watch's copy`() {
        val first = PayloadReducer.applyAlarms(WatchState(), Fixtures.payload(Fixtures.alarm(1L), generatedAt = now - 5_000L), now)
        assertEquals(listOf(1L), first.alarms!!.alarms.map { it.id })
        assertEquals(now, first.alarmsReceivedAt)
        assertEquals(now, first.phone.lastHeardAt)
        val second = PayloadReducer.applyAlarms(first, Fixtures.payload(Fixtures.alarm(2L), generatedAt = now), now + 1_000L)
        assertEquals(listOf(2L), second.alarms!!.alarms.map { it.id })
    }

    @Test
    fun `an older item read back later does not overwrite newer alarms`() {
        val current = PayloadReducer.applyAlarms(WatchState(), Fixtures.payload(Fixtures.alarm(2L), generatedAt = now), now)
        val stale = PayloadReducer.applyAlarms(current, Fixtures.payload(Fixtures.alarm(1L), generatedAt = now - MINUTE), now + 1_000L)
        assertEquals(current, stale)
    }

    @Test
    fun `a switch flipped on the watch shows at once and clears when the phone confirms`() {
        val synced = PayloadReducer.applyAlarms(WatchState(), Fixtures.payload(Fixtures.alarm(1L), generatedAt = now - 10_000L), now - 10_000L)
        val flipped = PayloadReducer.withPendingToggle(synced, 1L, enabled = false, now = now)
        val shown = PayloadReducer.shownAlarms(flipped, now).single()
        assertFalse(shown.enabled)
        assertTrue(shown.pending)

        // An item generated before the request is still on its way: keep showing the flip.
        val inFlight = PayloadReducer.applyAlarms(flipped, Fixtures.payload(Fixtures.alarm(1L), generatedAt = now - 1_000L), now + 500L)
        assertEquals(1, inFlight.pendingToggles.size)

        val confirmed = PayloadReducer.applyAlarms(flipped, Fixtures.payload(Fixtures.alarm(1L, enabled = false), generatedAt = now + 1_000L), now + 1_500L)
        assertTrue(confirmed.pendingToggles.isEmpty())
        assertFalse(PayloadReducer.shownAlarms(confirmed, now + 1_500L).single().enabled)
    }

    @Test
    fun `a switch the phone never confirmed snaps back`() {
        val synced = PayloadReducer.applyAlarms(WatchState(), Fixtures.payload(Fixtures.alarm(1L), generatedAt = now - 10_000L), now - 10_000L)
        val flipped = PayloadReducer.withPendingToggle(synced, 1L, enabled = false, now = now)
        val later = now + PayloadReducer.TOGGLE_TIMEOUT_MILLIS + 1_000L
        assertTrue(PayloadReducer.shownAlarms(flipped, later).single().enabled)
        assertTrue(PayloadReducer.shownAlarms(PayloadReducer.withoutPendingToggle(flipped, 1L), now).single().enabled)
    }

    @Test
    fun `removing the alarms item clears the watch's alarms`() {
        val synced = PayloadReducer.applyAlarms(WatchState(), Fixtures.payload(Fixtures.alarm(1L)), now)
        val removed = PayloadReducer.removeAlarms(synced.copy(tileFocus = TileFocus(1L, now)), now + 1_000L)
        assertNull(removed.alarms)
        assertNull(removed.tileFocus)
    }

    @Test
    fun `appearance and language come from the phone`() {
        val palette = ThemeCatalog.palette(ThemeId.NEON, null).dark
        val state = PayloadReducer.applyAppearance(WatchState(), WearAppearancePayload(ThemeId.NEON, "cyberpunk", true, palette), now)
        assertEquals(ThemeId.NEON, state.appearance!!.themeId)
        assertNull(PayloadReducer.applyAppearance(state, null, now).appearance)
        assertEquals("en", WatchState().language)
        assertEquals("th", PayloadReducer.applyAlarms(WatchState(), Fixtures.payload(language = "th"), now).language)
        assertEquals("en", PayloadReducer.applyAlarms(WatchState(), Fixtures.payload(language = "de"), now).language)
    }

    @Test
    fun `next ring is the earliest of alarms, the phone's other rings and the watch nap`() {
        val alarms = Fixtures.payload(Fixtures.alarm(1L, 6, 30), Fixtures.alarm(2L, 5, 45, enabled = false), Fixtures.alarm(3L, 7, 0))
        val state = WatchState(alarms = alarms)
        assertEquals(1L, NextAlarms.next(state, now)!!.alarm!!.id)

        val withNap = state.copy(nap = LocalNap(20, now, now + 20 * MINUTE))
        assertEquals(RingKind.NAP, NextAlarms.next(withNap, now)!!.kind)
        assertEquals(1L, NextAlarms.nextAlarm(withNap, now)!!.alarm!!.id)

        val calendar = state.copy(alarms = alarms.copy(next = NextAlarm(RingKind.CALENDAR, 9L, now + 2 * 60 * MINUTE, "Flight")))
        assertEquals("Flight", NextAlarms.nextAlarm(calendar, now)!!.label)
    }

    @Test
    fun `the tile keeps the alarm it switched off so it can switch it back on`() {
        val alarms = Fixtures.payload(Fixtures.alarm(1L, 6, 30), Fixtures.alarm(3L, 7, 0))
        val state = WatchState(alarms = alarms)
        assertEquals(1L, NextAlarms.tileSubject(state, now)!!.alarm.id)

        val off = PayloadReducer.applyAlarms(
            state.copy(tileFocus = TileFocus(1L, now)),
            Fixtures.payload(Fixtures.alarm(1L, 6, 30, enabled = false), Fixtures.alarm(3L, 7, 0), generatedAt = now + 1_000L),
            now + 1_000L,
        )
        val subject = NextAlarms.tileSubject(off, now + 2_000L)!!
        assertEquals(1L, subject.alarm.id)
        assertFalse(subject.enabled)
        // After a while the tile moves on to the next alarm that is on.
        assertEquals(3L, NextAlarms.tileSubject(off, now + NextAlarms.TILE_FOCUS_MILLIS + 5_000L)!!.alarm.id)
    }
}
