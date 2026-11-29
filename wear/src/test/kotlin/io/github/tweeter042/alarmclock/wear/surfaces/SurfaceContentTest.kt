package io.github.tweeter042.alarmclock.wear.surfaces

import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.wear.FakeSurfaceTexts
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import io.github.tweeter042.alarmclock.wear.data.LocalNap
import io.github.tweeter042.alarmclock.wear.data.NextAlarms
import io.github.tweeter042.alarmclock.wear.data.TileFocus
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.RingDecisions
import io.github.tweeter042.alarmclock.wear.sync.PayloadReducer
import io.github.tweeter042.alarmclock.wear.ui.format.AmPm
import io.github.tweeter042.alarmclock.wear.ui.format.DayRelation
import io.github.tweeter042.alarmclock.wear.ui.format.WatchFormats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceContentTest {
    private val now = Fixtures.NOW
    private val texts = FakeSurfaceTexts()
    private val zone = Fixtures.ZONE

    private fun state(vararg alarms: io.github.tweeter042.alarmclock.shared.wear.WearAlarm, use24h: Boolean = true) =
        WatchState(alarms = Fixtures.payload(*alarms, use24h = use24h))

    @Test
    fun `complication shows the next alarm as short and long text`() {
        val content = ComplicationContent.build(state(Fixtures.alarm(1L, 6, 30, label = "Work"), Fixtures.alarm(2L, 9, 0, label = "")), now, zone, texts)
        assertEquals("06:30", content.shortText)
        assertNull(content.shortTitle)
        assertEquals("06:30 Work", content.longText)
        assertEquals("Tomorrow", content.longTitle)
        assertEquals("Next alarm 06:30 Work", content.description)
        assertTrue(content.hasAlarm)
    }

    @Test
    fun `complication in 12-hour mode puts AM PM in the title`() {
        val content = ComplicationContent.build(state(Fixtures.alarm(1L, 18, 5, label = ""), use24h = false), now, zone, texts)
        assertEquals("6:05", content.shortText)
        assertEquals("PM", content.shortTitle)
        assertEquals("6:05 PM", content.longText)
    }

    @Test
    fun `complication without alarms`() {
        val content = ComplicationContent.build(state(Fixtures.alarm(1L, enabled = false)), now, zone, texts)
        assertFalse(content.hasAlarm)
        assertEquals("None", content.shortText)
        assertEquals("No alarms on", content.longText)
    }

    @Test
    fun `tile shows the next alarm with a switch-off button and the nap`() {
        val content = TileContent.build(state(Fixtures.alarm(1L, 6, 30, label = "Work")), now, zone, texts)
        assertEquals("06:30", content.time!!.full)
        assertEquals("Work", content.label)
        assertEquals("Tomorrow · in 8 h 0 min", content.detail)
        assertEquals(TileToggle(1L, enable = false, label = "Turn off"), content.toggle)
        assertEquals("Nap 20 min", content.napLabel)
        assertFalse(content.napActive)
    }

    @Test
    fun `tile keeps a switched-off alarm with a switch-on button`() {
        val base = state(Fixtures.alarm(1L, 6, 30), Fixtures.alarm(2L, 7, 0))
        val off = PayloadReducer.withPendingToggle(base, 1L, enabled = false, now = now).copy(tileFocus = TileFocus(1L, now))
        val pending = TileContent.build(off, now + 1_000L, zone, texts)
        assertEquals("Updating…", pending.detail)
        val confirmed = PayloadReducer.applyAlarms(off, Fixtures.payload(Fixtures.alarm(1L, 6, 30, enabled = false), Fixtures.alarm(2L, 7, 0), generatedAt = now + 2_000L), now + 2_000L)
        val content = TileContent.build(confirmed, now + 3_000L, zone, texts)
        assertEquals("06:30", content.time!!.full)
        assertEquals("Off", content.detail)
        assertEquals(TileToggle(1L, enable = true, label = "Turn on"), content.toggle)
    }

    @Test
    fun `tile shows a running nap and other rings from the phone`() {
        val napping = state(Fixtures.alarm(1L)).copy(nap = LocalNap(20, now, now + 20 * MINUTE))
        val content = TileContent.build(napping, now, zone, texts)
        assertEquals("Nap until 22:50", content.napLabel)
        assertTrue(content.napActive)

        val timerOnly = WatchState(alarms = Fixtures.payload(next = NextAlarm(RingKind.TIMER, 3L, now + 5 * MINUTE, "")))
        val other = TileContent.build(timerOnly, now, zone, texts)
        assertEquals("22:35", other.time!!.full)
        assertNull(other.toggle)
    }

    @Test
    fun `tile before the first sync and without alarms`() {
        assertEquals("Not synced yet", TileContent.build(WatchState(), now, zone, texts).label)
        val empty = TileContent.build(state(), now, zone, texts)
        assertEquals("No alarms on", empty.label)
        assertNull(empty.time)
        assertNull(empty.toggle)
        // A nap pressed a moment ago shows until the phone (or the watch) confirms it.
        assertEquals("Nap until 22:50", TileContent.build(state(), now, zone, texts, napRequestedAt = now).napLabel)
    }

    @Test
    fun `clock and duration formatting`() {
        val markers = AmPm("AM", "PM")
        assertEquals("07:05", WatchFormats.clock(7, 5, true, markers).full)
        assertEquals("12:00 AM", WatchFormats.clock(0, 0, false, markers).full)
        assertEquals("12:30 PM", WatchFormats.clock(12, 30, false, markers).full)
        assertEquals("11:59 PM", WatchFormats.clock(23, 59, false, markers).full)
        assertEquals("05:09", WatchFormats.duration(309_000L))
        assertEquals("1:05:09", WatchFormats.duration(3_909_000L))
        assertEquals("00:01.25", WatchFormats.duration(1_250L, centis = true))
        assertEquals("00:01", WatchFormats.countdown(200L))
        assertEquals("05:00", WatchFormats.countdown(299_100L))
        val until = WatchFormats.until(now, now + 7 * 60 * MINUTE + 11 * MINUTE + 1_000L)
        assertEquals(0, until.days)
        assertEquals(7, until.hours)
        assertEquals(12, until.minutes)
        assertTrue(WatchFormats.until(now, now).underAMinute)
        assertEquals(2, WatchFormats.until(now, now + 50 * 60 * MINUTE).days)
        assertEquals(DayRelation.TODAY, WatchFormats.dayRelation(now + MINUTE, now, zone))
        assertEquals(DayRelation.TOMORROW, WatchFormats.dayRelation(Fixtures.tomorrowAt(6, 0), now, zone))
        assertEquals(DayRelation.LATER, WatchFormats.dayRelation(now + 3 * 24 * 60 * MINUTE, now, zone))
        assertEquals("Wed 2", WatchFormats.shortDate(now + 3 * 24 * 60 * MINUTE, zone, "en"))
    }

    @Test
    fun `days without the phone the next alarm is the next occurrence that has not rung`() {
        val week = (0L..4L).map { Fixtures.dayAt(it) }
        val synced = state(Fixtures.alarm(1L, 6, 30, label = "Work", upcoming = week))
        // Tuesday 07:00: Monday and Tuesday are past.
        val tuesday = Fixtures.dayAt(1, 7, 0)
        assertEquals(week[2], NextAlarms.next(synced, tuesday)!!.at)
        assertEquals(week[2], NextAlarms.nextAlarm(synced, tuesday)!!.at)
        assertEquals("Work", TileContent.build(synced, tuesday, zone, texts).label)

        // Wednesday's occurrence was dismissed in advance on the phone: Thursday is next.
        val handled = RingDecisions.phoneStopped(synced.rings, WearRingStopped("abc", 1L, week[2], RingOutcome.DISMISSED_IN_ADVANCE), tuesday).book
        assertEquals(week[3], NextAlarms.next(synced.copy(rings = handled), tuesday)!!.at)
        // After the last synced occurrence nothing is known until the phone is back.
        assertNull(NextAlarms.nextAlarm(synced, Fixtures.dayAt(5)))
    }
}
