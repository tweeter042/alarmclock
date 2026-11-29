package io.github.tweeter042.alarmclock.wear.ring

import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingSnoozed
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RingDecisionsTest {
    private val occ = Fixtures.tomorrowAt(6, 30)
    private val key = RingKey.alarm(1L, occ)
    private val spec = RingSpec.of(Fixtures.alarm(1L))

    private fun local(book: RingBook = RingBook(), now: Long = occ) = RingDecisions.startLocal(book, key, RingOrigin.SCHEDULE, spec, now)

    private fun tells(result: RingResult) = result.effects.filterIsInstance<RingEffect.Tell>().map { it.path }

    @Test
    fun `the watch rings by itself and tells the phone`() {
        val result = local()
        val ring = result.book.sounding!!
        assertEquals(key, ring.key)
        assertNull(ring.ringId)
        assertEquals(RingOrigin.SCHEDULE, ring.origin)
        assertEquals(listOf(WearPaths.MSG_WATCH_RINGING), tells(result))
    }

    @Test
    fun `the same occurrence from the local schedule rings once`() {
        val first = local().book
        val again = local(first, now = occ + 2_000L)
        assertEquals(first, again.book)
        assertTrue(again.effects.isEmpty())
    }

    @Test
    fun `RING_STARTED for an occurrence the watch is ringing only attaches the ring id`() {
        val ringing = local().book
        val result = RingDecisions.phoneStarted(ringing, Fixtures.ring(1L, occ, ringId = "abc"), 10, occ + 3_000L)
        assertEquals(1, result.book.active.size)
        val ring = result.book.active.single()
        assertEquals("abc", ring.ringId)
        assertEquals(occ, ring.startedAt)
        assertTrue(result.effects.isEmpty())
    }

    @Test
    fun `RING_STARTED first, then the local alarm, rings once`() {
        val fromPhone = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ), 10, occ - 1_000L).book
        val local = local(fromPhone, now = occ + 500L)
        assertEquals(1, local.book.active.size)
        assertEquals(RingOrigin.PHONE, local.book.active.single().origin)
        assertTrue(local.effects.isEmpty())
    }

    @Test
    fun `RING_STARTED for another occurrence of the same alarm rings separately`() {
        val ringing = local().book
        val other = RingDecisions.phoneStarted(ringing, Fixtures.ring(1L, occ + 24 * 60 * MINUTE, ringId = "next"), 10, occ)
        assertEquals(2, other.book.active.size)
        // The older one keeps sounding; the new one waits its turn.
        assertEquals(key, other.book.sounding!!.key)
    }

    @Test
    fun `dismiss on the watch tells the phone and the occurrence never rings again`() {
        val ringing = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ, ringId = "abc"), 10, occ).book
        val seq = ringing.sounding!!.seq
        val result = RingDecisions.userDismiss(ringing, seq, occ + MINUTE)
        assertNull(result.book.sounding)
        val tell = result.effects.single() as RingEffect.Tell
        assertEquals(WearPaths.MSG_WATCH_DISMISS, tell.path)
        assertEquals("abc", tell.action.ringId)
        assertEquals(1L, tell.action.alarmId)
        assertEquals(occ, tell.action.occurrenceAt)
        assertTrue(result.book.isHandled(key))
        assertEquals(result.book, local(result.book, now = occ + 2 * MINUTE).book)
    }

    @Test
    fun `RING_STARTED right after a watch dismiss repeats the dismiss with the ring id`() {
        val ringing = local().book
        val dismissed = RingDecisions.userDismiss(ringing, ringing.sounding!!.seq, occ + 5_000L).book
        val result = RingDecisions.phoneStarted(dismissed, Fixtures.ring(1L, occ, ringId = "late"), 10, occ + 8_000L)
        assertNull(result.book.sounding)
        val tell = result.effects.single() as RingEffect.Tell
        assertEquals(WearPaths.MSG_WATCH_DISMISS, tell.path)
        assertEquals("late", tell.action.ringId)
    }

    @Test
    fun `RING_STARTED minutes after a watch dismiss rings again (awake check)`() {
        val ringing = local().book
        val dismissed = RingDecisions.userDismiss(ringing, ringing.sounding!!.seq, occ + 5_000L).book
        val result = RingDecisions.phoneStarted(dismissed, Fixtures.ring(1L, occ, ringId = "abc", startedAt = occ + 4 * MINUTE), 10, occ + 4 * MINUTE)
        assertEquals("abc", result.book.sounding!!.ringId)
        assertFalse(result.book.isHandled(key))
    }

    @Test
    fun `snooze on the watch tells the phone and re-rings at the end of the snooze`() {
        val ringing = local().book
        val seq = ringing.sounding!!.seq
        val snoozed = RingDecisions.userSnooze(ringing, seq, occ + MINUTE)
        val ring = snoozed.book.bySeq(seq)!!
        assertEquals(RingPhase.SNOOZED, ring.phase)
        assertEquals(occ + MINUTE + 5 * MINUTE, ring.snoozedUntil)
        assertEquals(listOf(WearPaths.MSG_WATCH_SNOOZE), tells(snoozed))
        assertNull(snoozed.book.sounding)

        val due = RingDecisions.snoozeDue(snoozed.book, seq, occ + 6 * MINUTE)
        assertEquals(RingPhase.RINGING, due.book.bySeq(seq)!!.phase)
        assertEquals(occ + 6 * MINUTE, due.book.bySeq(seq)!!.startedAt)
        assertEquals(listOf(WearPaths.MSG_WATCH_RINGING), tells(due))
    }

    @Test
    fun `snooze is not offered when the alarm does not allow it`() {
        val noSnooze = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, spec.copy(snoozeAllowed = false), occ).book
        val result = RingDecisions.userSnooze(noSnooze, noSnooze.sounding!!.seq, occ + MINUTE)
        assertEquals(noSnooze, result.book)
    }

    @Test
    fun `RING_STARTED right after a watch snooze repeats the snooze`() {
        val ringing = local().book
        val seq = ringing.sounding!!.seq
        val snoozed = RingDecisions.userSnooze(ringing, seq, occ + 10_000L).book
        val result = RingDecisions.phoneStarted(snoozed, Fixtures.ring(1L, occ, ringId = "abc"), 10, occ + 20_000L)
        assertEquals(RingPhase.SNOOZED, result.book.bySeq(seq)!!.phase)
        val tell = result.effects.single() as RingEffect.Tell
        assertEquals(WearPaths.MSG_WATCH_SNOOZE, tell.path)
        assertEquals("abc", tell.action.ringId)
    }

    @Test
    fun `the phone's re-ring after its snooze rings the watch again`() {
        val ringing = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ, ringId = "abc"), 10, occ).book
        val seq = ringing.sounding!!.seq
        val snoozed = RingDecisions.phoneSnoozed(ringing, WearRingSnoozed("abc", 1L, occ, occ + 6 * MINUTE), occ + MINUTE).book
        assertNull(snoozed.sounding)
        assertEquals(occ + 6 * MINUTE, snoozed.bySeq(seq)!!.snoozedUntil)
        val again = RingDecisions.phoneStarted(snoozed, Fixtures.ring(1L, occ, ringId = "abc", startedAt = occ + 6 * MINUTE), 10, occ + 6 * MINUTE)
        assertEquals(seq, again.book.sounding!!.seq)
        assertTrue(again.effects.isEmpty())
    }

    @Test
    fun `RING_SNOOZED and RING_STOPPED match the watch's own ring by occurrence`() {
        val ringing = local().book
        val seq = ringing.sounding!!.seq
        val snoozed = RingDecisions.phoneSnoozed(ringing, WearRingSnoozed("abc", 1L, occ, occ + 5 * MINUTE), occ + MINUTE).book
        assertEquals("abc", snoozed.bySeq(seq)!!.ringId)
        val stopped = RingDecisions.phoneStopped(snoozed, WearRingStopped("abc", 1L, occ, RingOutcome.DISMISSED), occ + 2 * MINUTE).book
        assertTrue(stopped.active.isEmpty())
        assertTrue(stopped.isHandled(key))
    }

    @Test
    fun `RING_STOPPED for an occurrence the watch has not rung keeps the local alarm quiet`() {
        val stopped = RingDecisions.phoneStopped(RingBook(), WearRingStopped("abc", 1L, occ, RingOutcome.DISMISSED), occ - 2_000L).book
        assertTrue(stopped.isHandled(key))
        assertNull(local(stopped, now = occ + 1_000L).book.sounding)
    }

    @Test
    fun `RING_STOPPED without ring details is ignored`() {
        val ringing = local().book
        val result = RingDecisions.phoneStopped(ringing, WearRingStopped("unknown", 0L, 0L, RingOutcome.DISMISSED), occ + MINUTE)
        assertEquals(ringing, result.book)
    }

    @Test
    fun `a phone ring stopped again after the awake check rings again on RING_STARTED`() {
        val ringing = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ, ringId = "abc"), 10, occ).book
        val stopped = RingDecisions.phoneStopped(ringing, WearRingStopped("abc", 1L, occ, RingOutcome.DISMISSED), occ + MINUTE).book
        val again = RingDecisions.phoneStarted(stopped, Fixtures.ring(1L, occ, ringId = "abc", startedAt = occ + 3 * MINUTE), 10, occ + 3 * MINUTE)
        assertEquals("abc", again.book.sounding!!.ringId)
    }

    @Test
    fun `test vibration rings without snooze and ends with its stop`() {
        val test = Fixtures.ring(0L, Fixtures.NOW, ringId = "watch-test-1", kind = RingKind.TEST)
        val ringing = RingDecisions.phoneStarted(RingBook(), test, 10, Fixtures.NOW).book
        val ring = ringing.sounding!!
        assertEquals(RingOrigin.TEST, ring.origin)
        assertFalse(ring.snoozeAllowed)
        val stopped = RingDecisions.phoneStopped(ringing, WearRingStopped("watch-test-1", 0L, Fixtures.NOW, RingOutcome.DISMISSED), Fixtures.NOW + 6_000L)
        assertTrue(stopped.book.active.isEmpty())
        assertTrue(stopped.book.handled.isEmpty())
    }

    @Test
    fun `an unanswered ring snoozes itself a few times, then goes quiet`() {
        var book = local().book
        val seq = book.sounding!!.seq
        repeat(RingDecisions.MAX_AUTO_SNOOZES) {
            val ring = book.bySeq(seq)!!
            val at = RingDecisions.autoTimeoutAt(ring)
            assertEquals(ring.startedAt + 10 * MINUTE + RingDecisions.AUTO_GRACE_MILLIS, at)
            book = RingDecisions.autoTimeout(book, seq, at).book
            assertEquals(RingPhase.SNOOZED, book.bySeq(seq)!!.phase)
            book = RingDecisions.snoozeDue(book, seq, book.bySeq(seq)!!.snoozedUntil!!).book
        }
        val last = RingDecisions.autoTimeout(book, seq, RingDecisions.autoTimeoutAt(book.bySeq(seq)!!)).book
        assertTrue(last.active.isEmpty())
        assertEquals(HandledBy.AUTO_SILENCE, last.handled.single().by)
    }

    @Test
    fun `an early timeout call changes nothing`() {
        val book = local().book
        val result = RingDecisions.autoTimeout(book, book.sounding!!.seq, occ + MINUTE)
        assertEquals(book, result.book)
    }

    @Test
    fun `watch timers extend by a minute and reset when stopped`() {
        val timerKey = RingKey.localTimer(4L, occ)
        val ringing = RingDecisions.startLocal(RingBook(), timerKey, RingOrigin.LOCAL_TIMER, spec, occ)
        assertTrue(ringing.effects.isEmpty())
        val seq = ringing.book.sounding!!.seq
        val extended = RingDecisions.userSnooze(ringing.book, seq, occ + 5_000L)
        assertEquals(listOf(RingEffect.ExtendTimer(4L, RingDecisions.TIMER_EXTEND_MILLIS)), extended.effects)
        assertTrue(extended.book.active.isEmpty())
        val stopped = RingDecisions.userDismiss(ringing.book, seq, occ + 5_000L)
        assertEquals(listOf(RingEffect.ResetTimer(4L)), stopped.effects)
    }

    @Test
    fun `the watch's own nap clears itself when dismissed`() {
        val napKey = RingKey.localNap(occ)
        val ringing = RingDecisions.startLocal(RingBook(), napKey, RingOrigin.LOCAL_NAP, spec, occ).book
        val result = RingDecisions.userDismiss(ringing, ringing.sounding!!.seq, occ + MINUTE)
        assertEquals(listOf(RingEffect.ClearNap), result.effects)
    }

    @Test
    fun `prune forgets old handled occurrences and dead rings`() {
        val dismissed = RingDecisions.userDismiss(local().book, 1L, occ + MINUTE).book
        assertTrue(dismissed.isHandled(key))
        val later = RingDecisions.prune(dismissed, occ + RingDecisions.HANDLED_KEEP_MILLIS + 2 * MINUTE)
        assertFalse(later.isHandled(key))
        val stuck = local().book
        assertTrue(RingDecisions.prune(stuck, occ + 4 * 60 * MINUTE).active.isEmpty())
    }

    @Test
    fun `missions decide how the watch can end a ring`() {
        val base = local().book.sounding!!
        assertEquals(DismissMode.Direct, RingRules.dismissMode(base, phoneReachable = true))
        val math = base.copy(missions = listOf(MissionType.MATH, MissionType.SHAKE))
        assertEquals(DismissMode.WatchMissions(listOf(MissionType.MATH, MissionType.SHAKE)), RingRules.dismissMode(math, phoneReachable = true))
        val barcode = base.copy(missions = listOf(MissionType.BARCODE))
        assertEquals(DismissMode.OnPhone, RingRules.dismissMode(barcode, phoneReachable = true))
        // Phone out of reach: the watch asks for its own mission instead of leaving it unstoppable.
        assertEquals(DismissMode.WatchMissions(listOf(MissionType.MATH)), RingRules.dismissMode(barcode, phoneReachable = false))
        val mixed = base.copy(missions = listOf(MissionType.TYPING, MissionType.SHAKE))
        assertEquals(DismissMode.WatchMissions(listOf(MissionType.SHAKE)), RingRules.dismissMode(mixed, phoneReachable = false))
    }
}
