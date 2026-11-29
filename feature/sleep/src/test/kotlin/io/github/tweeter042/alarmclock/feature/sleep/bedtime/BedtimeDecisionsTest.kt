package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BedtimeDecisionsTest {

    // --- Do Not Disturb at bedtime ------------------------------------------------------------

    @Test
    fun `dnd is switched on only when requested, allowed and currently off`() {
        assertEquals(BedtimeDndDecision.NotRequested, DndDecisions.atBedtime(false, true, InterruptionMode.ALL, true))
        assertEquals(BedtimeDndDecision.NoAccess, DndDecisions.atBedtime(true, false, InterruptionMode.ALL, true))
        assertEquals(BedtimeDndDecision.AlreadyActive, DndDecisions.atBedtime(true, true, InterruptionMode.PRIORITY, true))
        assertEquals(BedtimeDndDecision.AlreadyActive, DndDecisions.atBedtime(true, true, InterruptionMode.NONE, true))
        assertEquals(BedtimeDndDecision.AlreadyActive, DndDecisions.atBedtime(true, true, InterruptionMode.UNKNOWN, true))
    }

    @Test
    fun `alarms always get through`() {
        // The user's priority policy lets alarms through: keep their exceptions (favourites, …).
        assertEquals(BedtimeDndDecision.Enable(InterruptionMode.PRIORITY), DndDecisions.atBedtime(true, true, InterruptionMode.ALL, alarmsAllowedInPriority = true))
        // It would mute alarms: use "alarms only" instead.
        assertEquals(BedtimeDndDecision.Enable(InterruptionMode.ALARMS), DndDecisions.atBedtime(true, true, InterruptionMode.ALL, alarmsAllowedInPriority = false))
    }

    // --- Do Not Disturb in the morning --------------------------------------------------------

    @Test
    fun `only our own dnd is undone, and only if nothing changed`() {
        assertEquals(WakeDndDecision.NOTHING, DndDecisions.atWake(true, null, InterruptionMode.PRIORITY, true))
        assertEquals(WakeDndDecision.RESTORE, DndDecisions.atWake(true, InterruptionMode.PRIORITY, InterruptionMode.PRIORITY, true))
        assertEquals(WakeDndDecision.RESTORE, DndDecisions.atWake(true, InterruptionMode.ALARMS, InterruptionMode.ALARMS, true))
        // The user already switched it off, or picked another mode: their choice stays.
        assertEquals(WakeDndDecision.FORGET, DndDecisions.atWake(true, InterruptionMode.PRIORITY, InterruptionMode.ALL, true))
        assertEquals(WakeDndDecision.FORGET, DndDecisions.atWake(true, InterruptionMode.PRIORITY, InterruptionMode.NONE, true))
        // Access withdrawn overnight: nothing we can do.
        assertEquals(WakeDndDecision.FORGET, DndDecisions.atWake(true, InterruptionMode.PRIORITY, InterruptionMode.PRIORITY, false))
    }

    @Test
    fun `dnd stays on when the user does not want it switched off`() {
        assertEquals(WakeDndDecision.NOTHING, DndDecisions.atWake(false, InterruptionMode.PRIORITY, InterruptionMode.PRIORITY, true))
        assertEquals(WakeDndDecision.FORGET, DndDecisions.atWake(false, InterruptionMode.PRIORITY, InterruptionMode.ALL, true))
    }

    @Test
    fun `only finished wake-up alarms end the night`() {
        assertTrue(DndDecisions.endsTheNight(RingKind.ALARM, RingOutcome.DISMISSED))
        assertTrue(DndDecisions.endsTheNight(RingKind.ALARM, RingOutcome.DISMISSED_ON_WATCH))
        assertTrue(DndDecisions.endsTheNight(RingKind.ALARM, RingOutcome.AUTO_DISMISSED))
        assertTrue(DndDecisions.endsTheNight(RingKind.CALENDAR, RingOutcome.DISMISSED))
        assertFalse(DndDecisions.endsTheNight(RingKind.ALARM, RingOutcome.CANCELLED))
        assertFalse(DndDecisions.endsTheNight(RingKind.ALARM, RingOutcome.MISSED))
        assertFalse(DndDecisions.endsTheNight(RingKind.TIMER, RingOutcome.DISMISSED))
        assertFalse(DndDecisions.endsTheNight(RingKind.NAP, RingOutcome.DISMISSED))
        assertFalse(DndDecisions.endsTheNight(RingKind.TEST, RingOutcome.DISMISSED))
    }

    // --- Battery -------------------------------------------------------------------------------

    @Test
    fun `battery warning below the threshold when not charging`() {
        assertTrue(BatteryDecisions.shouldWarn(true, 15, charging = false, thresholdPercent = 20))
        assertFalse(BatteryDecisions.shouldWarn(true, 15, charging = true, thresholdPercent = 20))
        assertFalse(BatteryDecisions.shouldWarn(true, 20, charging = false, thresholdPercent = 20))
        assertFalse(BatteryDecisions.shouldWarn(false, 5, charging = false, thresholdPercent = 20))
        assertFalse(BatteryDecisions.shouldWarn(true, null, charging = false, thresholdPercent = 20))
        // A nonsense threshold never makes every night a warning.
        assertFalse(BatteryDecisions.shouldWarn(true, 99, charging = false, thresholdPercent = 500))
    }

    // --- The night ------------------------------------------------------------------------------

    private val bedtime = 1_000_000_000L
    private val hour = 3_600_000L

    @Test
    fun `the morning alarm is the next ring within the night`() {
        assertEquals(bedtime + 8 * hour, NightPlan.morningAlarmAt(bedtime, NextAlarm(RingKind.ALARM, 1, bedtime + 8 * hour, "")))
        assertNull(NightPlan.morningAlarmAt(bedtime, NextAlarm(RingKind.ALARM, 1, bedtime + 20 * hour, "")))
        assertNull(NightPlan.morningAlarmAt(bedtime, NextAlarm(RingKind.ALARM, 1, bedtime - hour, "")))
        assertNull(NightPlan.morningAlarmAt(bedtime, NextAlarm(RingKind.TIMER, 1, bedtime + hour, "")))
        assertNull(NightPlan.morningAlarmAt(bedtime, null))
    }

    @Test
    fun `expected wake is the alarm, else bedtime plus the goal`() {
        assertEquals(bedtime + 7 * hour, NightPlan.expectedWake(bedtime, NextAlarm(RingKind.ALARM, 1, bedtime + 7 * hour, ""), 480))
        assertEquals(bedtime + 8 * hour, NightPlan.expectedWake(bedtime, null, 480))
    }

    @Test
    fun `dnd safety net is hours after the alarm, or the end of the goal`() {
        val alarm = NextAlarm(RingKind.ALARM, 1, bedtime + 8 * hour, "")
        assertEquals(bedtime + 8 * hour + NightPlan.DND_SAFETY_MARGIN_MILLIS, NightPlan.dndRestoreAt(bedtime, alarm, 480))
        assertEquals(bedtime + 9 * hour, NightPlan.dndRestoreAt(bedtime, null, 540))
    }

    @Test
    fun `a bedtime is logged once`() {
        val logs = listOf(SleepLog(id = 1, bedtimeAt = bedtime, wakeAt = bedtime + 8 * hour))
        assertTrue(NightPlan.alreadyLogged(logs, bedtime))
        assertTrue(NightPlan.alreadyLogged(logs, bedtime + 20_000))
        assertFalse(NightPlan.alreadyLogged(logs, bedtime + 24 * hour))
        assertFalse(NightPlan.alreadyLogged(listOf(SleepLog(id = 2, bedtimeAt = null, wakeAt = bedtime)), bedtime))
    }
}
