package io.github.tweeter042.alarmclock.wear.ring

import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.shared.wear.WearMission
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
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
    fun `RING_STARTED for an occurrence the watch is ringing attaches the ring id and confirms it`() {
        val ringing = local().book
        val result = RingDecisions.phoneStarted(ringing, Fixtures.ring(1L, occ, ringId = "abc"), null, occ + 3_000L)
        assertEquals(1, result.book.active.size)
        val ring = result.book.active.single()
        assertEquals("abc", ring.ringId)
        assertEquals(occ, ring.startedAt)
        // The watch rings this phone ring: it says so with the phone's ring id (WATCH_ONLY).
        val tell = result.effects.single() as RingEffect.Tell
        assertEquals(WearPaths.MSG_WATCH_RINGING, tell.path)
        assertEquals(WearRingAction("abc", 1L, occ, occ + 3_000L), tell.action)
    }

    @Test
    fun `a phone ring the watch starts ringing is confirmed to the phone`() {
        val result = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ, ringId = "abc"), null, occ + 1_000L)
        assertEquals(RingOrigin.PHONE, result.book.sounding!!.origin)
        val tell = result.effects.single() as RingEffect.Tell
        assertEquals(WearPaths.MSG_WATCH_RINGING, tell.path)
        assertEquals("abc", tell.action.ringId)
        assertEquals(occ, tell.action.occurrenceAt)
    }

    @Test
    fun `RING_STARTED first, then the local alarm, rings once`() {
        val fromPhone = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ), null, occ - 1_000L).book
        val local = local(fromPhone, now = occ + 500L)
        assertEquals(1, local.book.active.size)
        assertEquals(RingOrigin.PHONE, local.book.active.single().origin)
        assertTrue(local.effects.isEmpty())
    }

    @Test
    fun `RING_STARTED for another occurrence of the same alarm rings separately`() {
        val ringing = local().book
        val other = RingDecisions.phoneStarted(ringing, Fixtures.ring(1L, occ + 24 * 60 * MINUTE, ringId = "next"), null, occ)
        assertEquals(2, other.book.active.size)
        // The older one keeps sounding; the new one waits its turn.
        assertEquals(key, other.book.sounding!!.key)
    }

    @Test
    fun `dismiss on the watch tells the phone and the occurrence never rings again`() {
        val ringing = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ, ringId = "abc"), null, occ).book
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
    fun `a ring with missions is only dismissed once they are done, also while snoozed`() {
        val math = RingSpec.of(Fixtures.alarm(1L, missions = listOf(MissionType.MATH)))
        val ringing = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, math, occ).book
        val seq = ringing.sounding!!.seq
        val snoozed = RingDecisions.userSnooze(ringing, seq, occ + MINUTE).book

        // The snoozed notification's Dismiss (or any other button): refused, nothing sent.
        val skipped = RingDecisions.userDismiss(snoozed, seq, occ + 2 * MINUTE)
        assertEquals(snoozed, skipped.book)
        assertTrue(skipped.effects.isEmpty())

        // The ring screen after the missions.
        val done = RingDecisions.userDismiss(snoozed, seq, occ + 2 * MINUTE, missionsDone = true)
        assertTrue(done.book.active.isEmpty())
        assertEquals(listOf(WearPaths.MSG_WATCH_DISMISS), tells(done))
    }

    @Test
    fun `a snoozed ring without missions can be dismissed from its notification`() {
        val ringing = local().book
        val seq = ringing.sounding!!.seq
        val snoozed = RingDecisions.userSnooze(ringing, seq, occ + MINUTE).book
        val result = RingDecisions.userDismiss(snoozed, seq, occ + 2 * MINUTE)
        assertTrue(result.book.active.isEmpty())
        assertEquals(listOf(WearPaths.MSG_WATCH_DISMISS), tells(result))
    }

    @Test
    fun `RING_STARTED right after a watch dismiss repeats the dismiss with the ring id`() {
        val ringing = local().book
        val dismissed = RingDecisions.userDismiss(ringing, ringing.sounding!!.seq, occ + 5_000L).book
        val result = RingDecisions.phoneStarted(dismissed, Fixtures.ring(1L, occ, ringId = "late"), null, occ + 8_000L)
        assertNull(result.book.sounding)
        val tell = result.effects.single() as RingEffect.Tell
        assertEquals(WearPaths.MSG_WATCH_DISMISS, tell.path)
        assertEquals("late", tell.action.ringId)
    }

    @Test
    fun `RING_STARTED minutes after a watch dismiss rings again (awake check)`() {
        val ringing = local().book
        val dismissed = RingDecisions.userDismiss(ringing, ringing.sounding!!.seq, occ + 5_000L).book
        val result = RingDecisions.phoneStarted(dismissed, Fixtures.ring(1L, occ, ringId = "abc", startedAt = occ + 4 * MINUTE), null, occ + 4 * MINUTE)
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
        val result = RingDecisions.phoneStarted(snoozed, Fixtures.ring(1L, occ, ringId = "abc"), null, occ + 20_000L)
        assertEquals(RingPhase.SNOOZED, result.book.bySeq(seq)!!.phase)
        val tell = result.effects.single() as RingEffect.Tell
        assertEquals(WearPaths.MSG_WATCH_SNOOZE, tell.path)
        assertEquals("abc", tell.action.ringId)
    }

    @Test
    fun `the phone's re-ring after its snooze rings the watch again`() {
        val ringing = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ, ringId = "abc"), null, occ).book
        val seq = ringing.sounding!!.seq
        val snoozed = RingDecisions.phoneSnoozed(ringing, WearRingSnoozed("abc", 1L, occ, occ + 6 * MINUTE), occ + MINUTE).book
        assertNull(snoozed.sounding)
        assertEquals(occ + 6 * MINUTE, snoozed.bySeq(seq)!!.snoozedUntil)
        val again = RingDecisions.phoneStarted(snoozed, Fixtures.ring(1L, occ, ringId = "abc", startedAt = occ + 6 * MINUTE), null, occ + 6 * MINUTE)
        assertEquals(seq, again.book.sounding!!.seq)
        assertEquals(listOf(WearPaths.MSG_WATCH_RINGING), tells(again))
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
        val ringing = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ, ringId = "abc"), null, occ).book
        val stopped = RingDecisions.phoneStopped(ringing, WearRingStopped("abc", 1L, occ, RingOutcome.DISMISSED), occ + MINUTE).book
        val again = RingDecisions.phoneStarted(stopped, Fixtures.ring(1L, occ, ringId = "abc", startedAt = occ + 3 * MINUTE), null, occ + 3 * MINUTE)
        assertEquals("abc", again.book.sounding!!.ringId)
    }

    @Test
    fun `a test alarm from the phone rings like any phone ring and is dismissed through the phone`() {
        val test = Fixtures.ring(3L, Fixtures.NOW, ringId = "test-1", kind = RingKind.TEST)
        val ringing = RingDecisions.phoneStarted(RingBook(), test, null, Fixtures.NOW)
        val ring = ringing.book.sounding!!
        assertEquals(RingOrigin.PHONE, ring.origin)
        assertEquals(listOf(WearPaths.MSG_WATCH_RINGING), tells(ringing))
        val dismissed = RingDecisions.userDismiss(ringing.book, ring.seq, Fixtures.NOW + 5_000L)
        assertEquals(WearRingAction("test-1", 3L, Fixtures.NOW, Fixtures.NOW + 5_000L), (dismissed.effects.single() as RingEffect.Tell).action)
    }

    @Test
    fun `a test ring stored by an older version is dropped`() {
        val legacy = local().book.let { book -> book.copy(active = book.active.map { it.copy(origin = RingOrigin.TEST) }) }
        assertTrue(RingDecisions.prune(legacy, occ + 1_000L).active.isEmpty())
    }

    @Test
    fun `an unanswered ring snoozes itself as often as the alarm allows, then goes quiet`() {
        var book = local().book
        val seq = book.sounding!!.seq
        // The synced alarm: automatic snooze, at most 3 snoozes (Fixtures' default).
        repeat(3) {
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
        assertEquals(DismissMode.WatchMissions(listOf(WearMission(MissionType.MATH), WearMission(MissionType.SHAKE))), RingRules.dismissMode(math, phoneReachable = true))
        val barcode = base.copy(missions = listOf(MissionType.BARCODE))
        assertEquals(DismissMode.OnPhone, RingRules.dismissMode(barcode, phoneReachable = true))
        // Phone out of reach: the watch asks for its own mission instead of leaving it unstoppable.
        assertEquals(DismissMode.WatchMissions(listOf(WearMission(MissionType.MATH))), RingRules.dismissMode(barcode, phoneReachable = false))
        val mixed = base.copy(missions = listOf(MissionType.TYPING, MissionType.SHAKE))
        assertEquals(DismissMode.WatchMissions(listOf(WearMission(MissionType.SHAKE))), RingRules.dismissMode(mixed, phoneReachable = false))
    }

    // --- synced mission settings ------------------------------------------------------------------

    private val hardMath = WearMission(MissionType.MATH, MissionDifficulty.HARD, 5)
    private val gentleShake = WearMission(MissionType.SHAKE, MissionDifficulty.EASY, 40)

    @Test
    fun `the watch runs the missions with the difficulty and count set on the phone`() {
        val alarm = Fixtures.alarm(1L, missions = listOf(MissionType.MATH, MissionType.SHAKE)).copy(missionConfigs = listOf(hardMath, gentleShake))
        val ring = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, RingSpec.of(alarm), occ).book.sounding!!
        assertEquals(listOf(hardMath, gentleShake), RingRules.missions(ring))
        assertEquals(DismissMode.WatchMissions(listOf(hardMath, gentleShake)), RingRules.dismissMode(ring, phoneReachable = true))
        // Without settings (an older phone) the defaults apply.
        val older = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, RingSpec.of(alarm.copy(missionConfigs = emptyList())), occ).book.sounding!!
        assertEquals(listOf(WearMission(MissionType.MATH, MissionDifficulty.MEDIUM, 3), WearMission(MissionType.SHAKE, MissionDifficulty.MEDIUM, 30)), RingRules.missions(older))
    }

    @Test
    fun `a phone-only mission keeps its place, the watch's own ones keep their settings when the phone is away`() {
        val qr = WearMission(MissionType.BARCODE)
        val alarm = Fixtures.alarm(1L, missions = listOf(MissionType.BARCODE, MissionType.MATH)).copy(missionConfigs = listOf(qr, hardMath))
        val ring = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, RingSpec.of(alarm), occ).book.sounding!!
        assertEquals(DismissMode.OnPhone, RingRules.dismissMode(ring, phoneReachable = true))
        assertEquals(DismissMode.WatchMissions(listOf(hardMath)), RingRules.dismissMode(ring, phoneReachable = false))
    }

    @Test
    fun `missions get harder with every snooze when the alarm says so`() {
        val alarm = Fixtures.alarm(1L, missions = listOf(MissionType.MATH)).copy(
            missionConfigs = listOf(WearMission(MissionType.MATH, MissionDifficulty.EASY, 2)),
            snoozeMode = SnoozeMode.HARDER_EACH_TIME,
            snoozeMaxCount = 0,
        )
        var book = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, RingSpec.of(alarm), occ).book
        val seq = book.sounding!!.seq
        assertEquals(MissionDifficulty.EASY, RingRules.missions(book.bySeq(seq)!!).single().difficulty)
        book = RingDecisions.userSnooze(book, seq, occ + MINUTE).book
        book = RingDecisions.snoozeDue(book, seq, occ + 6 * MINUTE).book
        assertEquals(MissionDifficulty.MEDIUM, RingRules.missions(book.bySeq(seq)!!).single().difficulty)
        assertEquals(2, RingRules.missions(book.bySeq(seq)!!).single().count)
    }

    @Test
    fun `a phone ring brings its missions already raised for its snoozes`() {
        val payload = Fixtures.ring(1L, occ, ringId = "abc", missions = listOf(MissionType.MATH))
            .copy(missionConfigs = listOf(WearMission(MissionType.MATH, MissionDifficulty.HARD, 4)), snoozeCount = 1)
        val alarm = Fixtures.alarm(1L, missions = listOf(MissionType.MATH)).copy(snoozeMode = SnoozeMode.HARDER_EACH_TIME, snoozeMaxCount = 0)
        val book = RingDecisions.phoneStarted(RingBook(), payload, alarm, occ).book
        val ring = book.sounding!!
        assertEquals(1, ring.snoozeCount)
        // Not raised again for the snooze the phone already counted…
        assertEquals(MissionDifficulty.HARD, RingRules.missions(ring).single().difficulty)
        // …but for the next one.
        val again = RingDecisions.snoozeDue(RingDecisions.userSnooze(book, ring.seq, occ + MINUTE).book, ring.seq, occ + 6 * MINUTE).book
        assertEquals(MissionDifficulty.EXPERT, RingRules.missions(again.bySeq(ring.seq)!!).single().difficulty)
    }

    // --- the automatic action follows the alarm ---------------------------------------------------

    private fun autoSnoozes(alarm: io.github.tweeter042.alarmclock.shared.wear.WearAlarm, limit: Int = 10): Int {
        var book = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, RingSpec.of(alarm), occ).book
        val seq = book.sounding!!.seq
        var snoozes = 0
        while (snoozes < limit) {
            book = RingDecisions.autoTimeout(book, seq, RingDecisions.autoTimeoutAt(book.bySeq(seq)!!)).book
            val ring = book.bySeq(seq) ?: return snoozes
            snoozes++
            book = RingDecisions.snoozeDue(book, seq, ring.snoozedUntil!!).book
        }
        return snoozes
    }

    @Test
    fun `nobody answers - the watch does what the phone would`() {
        assertEquals(0, autoSnoozes(Fixtures.alarm(1L).copy(autoAction = AutoAction.DISMISS)))
        assertEquals(1, autoSnoozes(Fixtures.alarm(1L).copy(snoozeMaxCount = 1)))
        assertEquals(5, autoSnoozes(Fixtures.alarm(1L).copy(snoozeMaxCount = 5)))
        // Unlimited snoozes: it keeps snoozing (stopped here after ten).
        assertEquals(10, autoSnoozes(Fixtures.alarm(1L).copy(snoozeMaxCount = 0)))
        // Snoozing switched off: it stops at once…
        assertEquals(0, autoSnoozes(Fixtures.alarm(1L).copy(snoozeEnabled = false, snoozeAllowed = false)))
        // …but missions-to-snooze only stops snoozing by hand.
        assertEquals(3, autoSnoozes(Fixtures.alarm(1L).copy(snoozeEnabled = true, snoozeAllowed = false)))
    }

    @Test
    fun `automatic snoozes get shorter with a decreasing snooze`() {
        val alarm = Fixtures.alarm(1L, snoozeMinutes = 9).copy(snoozeMode = SnoozeMode.DECREASING, snoozeDecreaseStepMinutes = 3, snoozeMinDurationMinutes = 2, snoozeMaxCount = 0)
        var book = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, RingSpec.of(alarm), occ).book
        val seq = book.sounding!!.seq
        val lengths = (0 until 4).map {
            val at = RingDecisions.autoTimeoutAt(book.bySeq(seq)!!)
            book = RingDecisions.autoTimeout(book, seq, at).book
            val until = book.bySeq(seq)!!.snoozedUntil!!
            book = RingDecisions.snoozeDue(book, seq, until).book
            ((until - at) / MINUTE).toInt()
        }
        assertEquals(listOf(9, 6, 3, 2), lengths)
    }

    @Test
    fun `snoozes by hand count toward the limit and follow the snooze length`() {
        val alarm = Fixtures.alarm(1L, snoozeMinutes = 10).copy(snoozeMaxCount = 2, snoozeMode = SnoozeMode.DECREASING, snoozeDecreaseStepMinutes = 4)
        var book = RingDecisions.startLocal(RingBook(), key, RingOrigin.SCHEDULE, RingSpec.of(alarm), occ).book
        val seq = book.sounding!!.seq
        book = RingDecisions.userSnooze(book, seq, occ).book
        assertEquals(occ + 10 * MINUTE, book.bySeq(seq)!!.snoozedUntil)
        book = RingDecisions.snoozeDue(book, seq, occ + 10 * MINUTE).book
        assertEquals(6, RingRules.snoozeMinutes(book.bySeq(seq)!!))
        book = RingDecisions.userSnooze(book, seq, occ + 10 * MINUTE).book
        book = RingDecisions.snoozeDue(book, seq, occ + 16 * MINUTE).book
        val ring = book.bySeq(seq)!!
        assertFalse("limit reached", RingRules.canSnooze(ring))
        assertEquals(book, RingDecisions.userSnooze(book, seq, occ + 17 * MINUTE).book)
        // And nobody answering now stops it.
        assertTrue(RingDecisions.autoTimeout(book, seq, RingDecisions.autoTimeoutAt(ring)).book.active.isEmpty())
    }

    @Test
    fun `a phone ring follows the synced alarm, others the defaults, and timers stop`() {
        val alarm = Fixtures.alarm(1L).copy(autoAction = AutoAction.DISMISS)
        val phone = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(1L, occ, ringId = "abc"), alarm, occ).book.sounding!!
        assertEquals(RingPolicy.of(alarm), phone.policy)
        assertNull(RingDecisions.autoSnoozeMinutes(phone))
        // A calendar alarm: the watch does not have its settings.
        val calendar = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(9L, occ, ringId = "cal", kind = RingKind.CALENDAR), alarm, occ).book.sounding!!
        assertEquals(5, RingDecisions.autoSnoozeMinutes(calendar))
        val timer = RingDecisions.phoneStarted(RingBook(), Fixtures.ring(4L, occ, ringId = "t", kind = RingKind.TIMER), null, occ).book.sounding!!
        assertNull(RingDecisions.autoSnoozeMinutes(timer))
    }

    @Test
    fun `a ring stored by an older version keeps the former rule`() {
        val legacy = local().book.sounding!!.copy(policy = null)
        assertEquals(5, RingDecisions.autoSnoozeMinutes(legacy))
        assertNull(RingDecisions.autoSnoozeMinutes(legacy.copy(autoSnoozes = RingDecisions.LEGACY_MAX_AUTO_SNOOZES)))
        assertTrue(RingRules.canSnooze(legacy.copy(snoozeCount = 50)))
    }
}
