package io.github.tweeter042.alarmclock.wear.schedule

import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.Fixtures.MINUTE
import io.github.tweeter042.alarmclock.wear.WatchEngine
import io.github.tweeter042.alarmclock.wear.clock.TimerLogic
import io.github.tweeter042.alarmclock.wear.data.LocalNap
import io.github.tweeter042.alarmclock.wear.data.SmartWakeResult
import io.github.tweeter042.alarmclock.wear.data.SmartWakeSession
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.RingBook
import io.github.tweeter042.alarmclock.wear.ring.RingDecisions
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.RingSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulePlannerTest {
    private val now = Fixtures.NOW
    private val six = Fixtures.tomorrowAt(6, 30)

    private fun state(vararg alarms: io.github.tweeter042.alarmclock.shared.wear.WearAlarm) = WatchState(alarms = Fixtures.payload(*alarms))

    @Test
    fun `alarms the watch owns are registered at the phone's occurrence`() {
        val plan = SchedulePlanner.plan(
            state(
                Fixtures.alarm(1L, 6, 30),
                Fixtures.alarm(2L, 7, 0, mode = WatchRingMode.WATCH_ONLY),
                Fixtures.alarm(3L, 8, 0, mode = WatchRingMode.PHONE_ONLY),
                Fixtures.alarm(4L, 9, 0, enabled = false),
                Fixtures.alarm(5L, 10, 0, next = null),
            ),
            now,
        )
        assertEquals(
            listOf(WatchTrigger(TriggerType.ALARM, 1L, six, six), WatchTrigger(TriggerType.ALARM, 2L, Fixtures.tomorrowAt(7, 0), Fixtures.tomorrowAt(7, 0))),
            plan.triggers,
        )
        assertTrue(plan.dueNow.isEmpty())
        assertTrue(plan.triggers.all { it.isRing })
    }

    @Test
    fun `occurrences already rung or ringing are not registered again`() {
        val base = state(Fixtures.alarm(1L))
        val ringing = RingDecisions.startLocal(RingBook(), RingKey.alarm(1L, six), RingOrigin.SCHEDULE, RingSpec("x"), six).book
        assertTrue(SchedulePlanner.plan(base.copy(rings = ringing), now).triggers.isEmpty())
        val handled = RingDecisions.userDismiss(ringing, ringing.sounding!!.seq, six + MINUTE).book
        assertTrue(SchedulePlanner.plan(base.copy(rings = handled), now).triggers.isEmpty())
    }

    @Test
    fun `an occurrence missed by a few minutes rings now, an old one does not`() {
        val missed = state(Fixtures.alarm(1L, next = now - 4 * MINUTE))
        assertEquals(listOf(TriggerType.ALARM), SchedulePlanner.plan(missed, now).dueNow.map { it.type })
        val old = state(Fixtures.alarm(1L, next = now - SchedulePlanner.MISSED_GRACE_MILLIS - MINUTE))
        val plan = SchedulePlanner.plan(old, now)
        assertTrue(plan.dueNow.isEmpty())
        assertTrue(plan.triggers.isEmpty())
    }

    @Test
    fun `snoozes, the watch nap and running timers are registered`() {
        val ringing = RingDecisions.startLocal(RingBook(), RingKey.alarm(1L, six), RingOrigin.SCHEDULE, RingSpec("x"), now).book
        val snoozed = RingDecisions.userSnooze(ringing, ringing.sounding!!.seq, now).book
        val timer = TimerLogic.create(3L, 10 * MINUTE, now)
        val paused = TimerLogic.pause(TimerLogic.create(4L, 10 * MINUTE, now), now + MINUTE)
        val plan = SchedulePlanner.plan(
            WatchState(rings = snoozed, nap = LocalNap(20, now, now + 20 * MINUTE), timers = listOf(timer, paused)),
            now,
        )
        assertEquals(
            listOf(
                WatchTrigger(TriggerType.SNOOZE, snoozed.active.single().seq, now + 5 * MINUTE, six),
                WatchTrigger(TriggerType.TIMER, 3L, now + 10 * MINUTE),
                WatchTrigger(TriggerType.NAP, RingKey.LOCAL_NAP_ID, now + 20 * MINUTE),
            ),
            plan.triggers,
        )
    }

    @Test
    fun `the backup of the phone's nap is registered a moment after its end`() {
        val backup = LocalNap(20, now, now + 20 * MINUTE, phoneNap = true)
        val plan = SchedulePlanner.plan(WatchState(nap = backup), now)
        assertEquals(
            listOf(WatchTrigger(TriggerType.NAP, RingKey.LOCAL_NAP_ID, now + 20 * MINUTE + LocalNap.PHONE_NAP_GRACE_MILLIS, now + 20 * MINUTE)),
            plan.triggers,
        )
        // Past it (the watch was off): it rings now.
        val late = SchedulePlanner.plan(WatchState(nap = backup), backup.ringsAt + MINUTE)
        assertEquals(listOf(TriggerType.NAP), late.dueNow.map { it.type })
        // Like an owned alarm, at most 10 minutes late: the phone rang that nap long ago.
        val hoursLate = SchedulePlanner.plan(WatchState(nap = backup), backup.ringsAt + 5 * 60 * MINUTE)
        assertTrue(hoursLate.dueNow.isEmpty())
        assertTrue(hoursLate.triggers.isEmpty())
        // The watch's own nap is the watch's alone: it rings however late.
        val own = LocalNap(20, now, now + 20 * MINUTE)
        assertEquals(listOf(TriggerType.NAP), SchedulePlanner.plan(WatchState(nap = own), own.until + 5 * 60 * MINUTE).dueNow.map { it.type })
    }

    @Test
    fun `a phone nap's backup long past its time is dropped unless it rang`() {
        val backup = LocalNap(20, now, now + 20 * MINUTE, phoneNap = true)
        val state = WatchState(nap = backup)
        assertEquals(state, SchedulePlanner.withoutStaleNapBackup(state, backup.ringsAt + SchedulePlanner.MISSED_GRACE_MILLIS))
        assertNull(SchedulePlanner.withoutStaleNapBackup(state, backup.ringsAt + SchedulePlanner.MISSED_GRACE_MILLIS + 1).nap)
        // It rang (or rings, or snoozed itself): kept, so the phone's late ring can take it over.
        val rang = RingDecisions.startLocal(RingBook(), RingKey.localNap(backup.until), RingOrigin.LOCAL_NAP, WatchEngine.NAP_SPEC, backup.ringsAt).book
        val ringing = WatchState(nap = backup, rings = rang)
        assertEquals(ringing, SchedulePlanner.withoutStaleNapBackup(ringing, backup.ringsAt + 30 * MINUTE))
        // The watch's own nap always stays.
        val own = WatchState(nap = LocalNap(20, now, now + 20 * MINUTE))
        assertEquals(own, SchedulePlanner.withoutStaleNapBackup(own, now + 5 * 60 * MINUTE))
    }

    @Test
    fun `a timer that ended while the watch was off rings now`() {
        val timer = TimerLogic.create(3L, MINUTE, now - 30 * MINUTE)
        assertEquals(listOf(WatchTrigger(TriggerType.TIMER, 3L, now - 29 * MINUTE)), SchedulePlanner.plan(WatchState(timers = listOf(timer)), now).dueNow)
    }

    @Test
    fun `smart wake windows open with an exact alarm, also for phone-only alarms`() {
        val plan = SchedulePlanner.plan(
            state(Fixtures.alarm(1L, smartWake = true, window = 30), Fixtures.alarm(2L, 7, 0, mode = WatchRingMode.PHONE_ONLY, smartWake = true, window = 20)),
            now,
        )
        val windows = plan.triggers.filter { it.type == TriggerType.SMART_WAKE }
        assertEquals(
            listOf(WatchTrigger(TriggerType.SMART_WAKE, 1L, six - 30 * MINUTE, six), WatchTrigger(TriggerType.SMART_WAKE, 2L, Fixtures.tomorrowAt(6, 40), Fixtures.tomorrowAt(7, 0))),
            windows,
        )
        assertTrue(windows.none { it.isRing })
        assertNull(plan.smartWakeNow)
    }

    @Test
    fun `an open window without monitoring starts smart wake now`() {
        val inWindow = six - 10 * MINUTE
        val base = state(Fixtures.alarm(1L, smartWake = true, window = 30))
        assertEquals(SmartWakeTarget(1L, six, six - 30 * MINUTE), SchedulePlanner.plan(base, inWindow).smartWakeNow)

        val monitored = base.copy(smartWake = SmartWakeSession(1L, six, six - 30 * MINUTE, inWindow - MINUTE, inWindow - MINUTE))
        assertNull(SchedulePlanner.plan(monitored, inWindow).smartWakeNow)

        val stale = base.copy(smartWake = SmartWakeSession(1L, six, six - 30 * MINUTE, inWindow - 20 * MINUTE, inWindow - 10 * MINUTE))
        assertEquals(1L, SchedulePlanner.plan(stale, inWindow).smartWakeNow?.alarmId)

        val finished = base.copy(lastSmartWake = SmartWakeResult(1L, six))
        assertNull(SchedulePlanner.plan(finished, inWindow).smartWakeNow)

        // Too close to the alarm to be worth it.
        assertNull(SchedulePlanner.plan(base, six - MINUTE).smartWakeNow)
    }

    // --- a week of occurrences ------------------------------------------------------------------

    private val week = (0L..4L).map { Fixtures.dayAt(it) } + Fixtures.dayAt(7) + Fixtures.dayAt(8)

    @Test
    fun `every upcoming occurrence is registered, each on its own`() {
        val plan = SchedulePlanner.plan(state(Fixtures.alarm(1L, upcoming = week)), now)
        assertEquals(week.map { WatchTrigger(TriggerType.ALARM, 1L, it, it) }, plan.triggers)
        assertEquals(week.size, plan.triggers.map { it.identity }.toSet().size)
    }

    @Test
    fun `past occurrences are dropped and one missed by minutes rings now`() {
        val upcoming = listOf(now - 24 * 60 * MINUTE, now - 4 * MINUTE) + week
        val plan = SchedulePlanner.plan(state(Fixtures.alarm(1L, next = upcoming.first(), upcoming = upcoming)), now)
        assertEquals(listOf(now - 4 * MINUTE), plan.dueNow.map { it.occurrenceAt })
        assertEquals(week, plan.triggers.map { it.occurrenceAt })
    }

    @Test
    fun `days later without the phone the remaining occurrences still ring`() {
        // Synced on Sunday; it is Wednesday morning and the phone was never heard from since.
        val wednesday = Fixtures.dayAt(2, 5, 0)
        val plan = SchedulePlanner.plan(state(Fixtures.alarm(1L, upcoming = week)), wednesday)
        assertEquals(week.drop(2), plan.triggers.map { it.occurrenceAt })
        assertTrue(plan.dueNow.isEmpty())
    }

    @Test
    fun `occurrences already rung or handled by the phone are not registered again, later ones are`() {
        val monday = week.first()
        val stoppedOnPhone = RingDecisions.phoneStopped(RingBook(), WearRingStopped("abc", 1L, monday, RingOutcome.DISMISSED), now).book
        val plan = SchedulePlanner.plan(state(Fixtures.alarm(1L, upcoming = week)).copy(rings = stoppedOnPhone), now)
        assertEquals(week.drop(1), plan.triggers.map { it.occurrenceAt })
    }

    @Test
    fun `phone-only and switched-off alarms register none of their occurrences`() {
        val plan = SchedulePlanner.plan(
            state(Fixtures.alarm(1L, mode = WatchRingMode.PHONE_ONLY, upcoming = week), Fixtures.alarm(2L, enabled = false, upcoming = week)),
            now,
        )
        assertTrue(plan.triggers.isEmpty())
    }

    @Test
    fun `the next occurrence alone counts when it is beyond the phone's two weeks`() {
        val far = Fixtures.dayAt(30)
        val plan = SchedulePlanner.plan(state(Fixtures.alarm(1L, next = far, upcoming = emptyList())), now)
        assertEquals(listOf(WatchTrigger(TriggerType.ALARM, 1L, far, far)), plan.triggers)
    }

    @Test
    fun `the soonest occurrences are registered when there are very many`() {
        val alarms = (1L..40L).map { id -> Fixtures.alarm(id, next = week.first() + id * MINUTE, upcoming = week.map { it + id * MINUTE }) }
        val plan = SchedulePlanner.plan(state(*alarms.toTypedArray()), now)
        val rings = plan.triggers.filter { it.type == TriggerType.ALARM }
        assertEquals(SchedulePlanner.MAX_ALARM_TRIGGERS, rings.size)
        val soonest = alarms.flatMap { it.upcomingOccurrences }.sorted().take(SchedulePlanner.MAX_ALARM_TRIGGERS)
        assertEquals(soonest, rings.map { it.at })
    }

    @Test
    fun `smart wake watches the window of the next occurrence that has not rung`() {
        val monday = week.first()
        val alarm = Fixtures.alarm(1L, smartWake = true, window = 30, upcoming = week)
        val rung = RingDecisions.startLocal(RingBook(), RingKey.alarm(1L, monday), RingOrigin.SMART_WAKE, RingSpec("x"), monday - 10 * MINUTE).book
        val dismissed = RingDecisions.userDismiss(rung, rung.sounding!!.seq, monday - 9 * MINUTE).book
        val plan = SchedulePlanner.plan(state(alarm).copy(rings = dismissed), monday - 5 * MINUTE)
        val windows = plan.triggers.filter { it.type == TriggerType.SMART_WAKE }
        assertEquals(listOf(WatchTrigger(TriggerType.SMART_WAKE, 1L, week[1] - 30 * MINUTE, week[1])), windows)
    }
}
