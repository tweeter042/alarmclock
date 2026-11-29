package io.github.tweeter042.alarmclock.feature.sleep.home

import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepPlanningTest {
    private val zone = ZoneId.of("Asia/Bangkok")
    private fun at(d: Int, h: Int, m: Int): Long = ZonedDateTime.of(LocalDateTime.of(2026, 11, d, h, m), zone).toInstant().toEpochMilli()
    private val minute = 60_000L

    private val bedtime = BedtimeSettings(enabled = true, time = AlarmTime(22, 30), days = IsoDays.ALL, sleepGoalMinutes = 480)
    private val alarm = NextAlarm(RingKind.ALARM, 1, at(30, 6, 30), "Work")

    // --- Tonight ---------------------------------------------------------------------------------

    @Test
    fun `before bedtime the opportunity runs from bedtime to the alarm`() {
        val plan = TonightPlanner.plan(bedtime, alarm, at(29, 20, 0), zone)
        assertEquals(at(29, 22, 30), plan.bedtimeAt)
        assertEquals(alarm.triggerAt, plan.wakeAt)
        assertEquals(480, plan.opportunityMinutes)
        assertEquals(1f, plan.goalProgress)
        assertEquals(0, plan.shortfallMinutes)
        assertFalse(plan.countedFromNow)
        assertEquals("Work", plan.wakeLabel)
    }

    @Test
    fun `after bedtime it is counted from now`() {
        val plan = TonightPlanner.plan(bedtime, alarm, at(30, 0, 30), zone)
        assertEquals(at(29, 22, 30), plan.bedtimeAt)
        assertTrue(plan.countedFromNow)
        assertEquals(360, plan.opportunityMinutes)
        assertEquals(120, plan.shortfallMinutes)
        assertEquals(0.75f, plan.goalProgress, 0.001f)
    }

    @Test
    fun `an alarm a day away or a timer is not tonight's alarm`() {
        val far = TonightPlanner.plan(bedtime, NextAlarm(RingKind.ALARM, 1, at(29, 20, 0) + 30 * 60 * minute, ""), at(29, 20, 0), zone)
        assertNull(far.wakeAt)
        assertNull(far.opportunityMinutes)
        val timer = TonightPlanner.plan(bedtime, NextAlarm(RingKind.TIMER, 1, at(29, 20, 30), ""), at(29, 20, 0), zone)
        assertNull(timer.wakeAt)
    }

    @Test
    fun `without bedtime the opportunity starts now`() {
        val plan = TonightPlanner.plan(bedtime.copy(enabled = false), alarm, at(29, 23, 30), zone)
        assertFalse(plan.bedtimeEnabled)
        assertNull(plan.bedtimeAt)
        assertFalse(plan.countedFromNow)
        assertEquals(420, plan.opportunityMinutes)
    }

    @Test
    fun `a night with an unselected day has no bedtime`() {
        // Tonight is Sunday; only weekdays selected and the alarm is Monday 06:30: bedtime belongs to Sunday -> none.
        val weekdays = bedtime.copy(days = IsoDays.WEEKDAYS)
        val plan = TonightPlanner.plan(weekdays, alarm, at(29, 20, 0), zone)
        assertNull(plan.bedtimeAt)
        assertTrue(plan.bedtimeEnabled)
    }

    @Test
    fun `without an alarm tonight's bedtime still shows`() {
        val plan = TonightPlanner.plan(bedtime, null, at(29, 20, 0), zone)
        assertEquals(at(29, 22, 30), plan.bedtimeAt)
        assertNull(plan.opportunityMinutes)
        assertEquals(0f, plan.goalProgress)
    }

    // --- Last night -------------------------------------------------------------------------

    private fun stage(from: Long, minutes: Int, type: SleepStageType) = SleepStageInfo(from, from + minutes * minute, type)

    @Test
    fun `stages give the asleep time and awake parts do not count`() {
        val start = at(29, 23, 0)
        val stages = listOf(
            stage(start, 30, SleepStageType.LIGHT),
            stage(start + 30 * minute, 60, SleepStageType.DEEP),
            stage(start + 90 * minute, 15, SleepStageType.AWAKE),
            stage(start + 105 * minute, 45, SleepStageType.REM),
        )
        val session = SleepSessionInfo(start, start + 150 * minute, null, stages, "com.sec.android.app.shealth")
        val night = LastNight.pick(listOf(session), now = at(30, 8, 0))!!
        assertEquals(135, night.asleepMinutes)
        assertEquals(listOf(SleepStageType.DEEP, SleepStageType.REM, SleepStageType.LIGHT, SleepStageType.AWAKE), night.stageMinutes.map { it.first })
        assertEquals("com.sec.android.app.shealth", night.source)
    }

    @Test
    fun `a session without stages counts whole`() {
        val session = SleepSessionInfo(at(29, 23, 0), at(30, 6, 0), null, emptyList(), null)
        assertEquals(420, LastNight.pick(listOf(session), at(30, 8, 0))!!.asleepMinutes)
    }

    @Test
    fun `split recordings merge and a nap does not win over the night`() {
        val first = SleepSessionInfo(at(29, 23, 0), at(30, 2, 0), null, emptyList(), "a")
        val second = SleepSessionInfo(at(30, 2, 40), at(30, 6, 40), null, emptyList(), "a")
        val nap = SleepSessionInfo(at(30, 14, 0), at(30, 14, 40), null, emptyList(), "a")
        val night = LastNight.pick(listOf(nap, second, first), at(30, 18, 0))!!
        assertEquals(at(29, 23, 0), night.start)
        assertEquals(at(30, 6, 40), night.end)
        assertEquals(420, night.asleepMinutes)
    }

    @Test
    fun `sessions older than a day are not last night`() {
        val old = SleepSessionInfo(at(27, 23, 0), at(28, 6, 0), null, emptyList(), null)
        assertNull(LastNight.pick(listOf(old), at(30, 8, 0)))
        assertNull(LastNight.pick(emptyList(), at(30, 8, 0)))
    }
}
