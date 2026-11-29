package io.github.tweeter042.alarmclock.feature.sleep.stats

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageInfo
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepStatsCalculatorTest {
    private val zone = ZoneId.of("Asia/Bangkok")
    private val today = LocalDate.of(2026, 11, 29)
    private fun at(d: Int, h: Int, m: Int): Long = ZonedDateTime.of(LocalDateTime.of(2026, 11, d, h, m), zone).toInstant().toEpochMilli()
    private val minute = 60_000L

    private fun dismissed(d: Int, h: Int, m: Int, snoozes: Int = 0, missionSeconds: Int = 0, kind: RingKind = RingKind.ALARM, outcome: RingOutcome = RingOutcome.DISMISSED) = AlarmEvent(
        id = (d * 10_000 + h * 100 + m).toLong(),
        kind = kind,
        sourceId = 1,
        occurrenceAt = at(d, h, m) - snoozes * 9 * minute,
        startedAt = at(d, h, m) - snoozes * 9 * minute,
        endedAt = at(d, h, m),
        outcome = outcome,
        snoozeCount = snoozes,
        missionMillis = missionSeconds * 1_000L,
    )

    private fun compute(
        sessions: List<SleepSessionInfo> = emptyList(),
        logs: List<SleepLog> = emptyList(),
        events: List<AlarmEvent> = emptyList(),
        period: StatsPeriod = StatsPeriod.WEEK,
    ) = SleepStatsCalculator.compute(period, today, zone, 480, sessions, logs, events)

    @Test
    fun `the period ends today, oldest day first`() {
        val dates = SleepStatsCalculator.dates(StatsPeriod.WEEK, today)
        assertEquals(7, dates.size)
        assertEquals(LocalDate.of(2026, 11, 23), dates.first())
        assertEquals(today, dates.last())
        assertEquals(30, SleepStatsCalculator.dates(StatsPeriod.MONTH, today).size)
        val range = SleepStatsCalculator.queryRange(StatsPeriod.WEEK, today, zone)
        assertEquals(at(23, 0, 0) - 18 * 60 * minute, range.first)
        assertEquals(at(30, 0, 0), range.last)
    }

    @Test
    fun `health connect nights count asleep stages on the day they end`() {
        val start = at(28, 23, 0)
        val session = SleepSessionInfo(
            start, start + 450 * minute, null,
            listOf(
                SleepStageInfo(start, start + 400 * minute, SleepStageType.LIGHT),
                SleepStageInfo(start + 400 * minute, start + 450 * minute, SleepStageType.AWAKE),
            ),
            "com.sec.android.app.shealth",
        )
        val stats = compute(sessions = listOf(session))
        val day = stats.days.last { it.date == LocalDate.of(2026, 11, 29) }
        assertEquals(400, day.sleepMinutes)
        assertEquals(NightSource.HEALTH_CONNECT, day.source)
        assertEquals(6 * 60 + 30, day.wakeMinute)
        assertTrue(stats.hasHealthData)
        assertFalse(stats.hasEstimates)
    }

    @Test
    fun `without health connect a night is estimated from bedtime to the dismissed alarm`() {
        val log = SleepLog(id = 1, bedtimeAt = at(28, 22, 30), wakeAt = at(29, 6, 30))
        val stats = compute(logs = listOf(log), events = listOf(dismissed(29, 6, 50, snoozes = 2)))
        val day = stats.days.last()
        assertEquals(8 * 60 + 20, day.sleepMinutes)
        assertEquals(NightSource.ESTIMATED, day.source)
        assertEquals(6 * 60 + 50, day.wakeMinute)
        assertEquals(2, day.snoozes)
        assertTrue(stats.hasEstimates)
    }

    @Test
    fun `health connect wins over an estimate for the same night`() {
        val session = SleepSessionInfo(at(28, 23, 30), at(29, 6, 30), null, emptyList(), null)
        val log = SleepLog(id = 1, bedtimeAt = at(28, 22, 30), wakeAt = at(29, 6, 30))
        val day = compute(listOf(session), listOf(log), listOf(dismissed(29, 6, 40))).days.last()
        assertEquals(420, day.sleepMinutes)
        assertEquals(NightSource.HEALTH_CONNECT, day.source)
        // The wake-up time is the end of the recorded sleep, not the alarm.
        assertEquals(6 * 60 + 30, day.wakeMinute)
    }

    @Test
    fun `estimates ignore cancelled alarms, timers and implausible nights`() {
        val log = SleepLog(id = 1, bedtimeAt = at(28, 22, 30), wakeAt = at(29, 6, 30))
        val events = listOf(
            dismissed(28, 23, 0, kind = RingKind.TIMER),
            dismissed(29, 5, 0, outcome = RingOutcome.CANCELLED),
        )
        assertNull(compute(logs = listOf(log), events = events).days.last().sleepMinutes)
        // Dismissed 30 minutes after bedtime: not a night of sleep.
        assertNull(compute(logs = listOf(log), events = listOf(dismissed(28, 23, 0))).days.last().sleepMinutes)
    }

    @Test
    fun `snoozes, rings and missions per day`() {
        val events = listOf(
            dismissed(27, 6, 40, snoozes = 3, missionSeconds = 40),
            dismissed(28, 6, 35, snoozes = 1, missionSeconds = 80),
            dismissed(28, 14, 0, snoozes = 0, kind = RingKind.NAP),
            dismissed(29, 6, 30, snoozes = 0),
            dismissed(29, 7, 0, kind = RingKind.TEST, snoozes = 5),
        )
        val stats = compute(events = events)
        assertEquals(listOf(0, 0, 0, 0, 3, 1, 0), stats.days.map { it.snoozes })
        assertEquals(4, stats.totalSnoozes)
        // Average over the 3 days an alarm rang.
        assertEquals(4f / 3f, stats.averageSnoozes!!, 0.001f)
        assertEquals(60_000L, stats.averageMissionMillis)
        assertEquals(listOf(null, null, null, null, 40_000L, 80_000L, null), stats.days.map { it.missionMillis })
        assertTrue(stats.hasAlarmData)
    }

    @Test
    fun `wake-up times average and spread`() {
        val events = listOf(dismissed(25, 6, 30), dismissed(26, 6, 50), dismissed(27, 7, 10), dismissed(28, 6, 50))
        val stats = compute(events = events)
        assertEquals(6 * 60 + 50, stats.averageWakeMinute)
        // Deviations -20, 0, +20, 0 -> RMS 14 min.
        assertEquals(14, stats.wakeSpreadMinutes)
        assertEquals(WakeRegularity.REGULAR, SleepStatsCalculator.regularity(stats.wakeSpreadMinutes!!))
    }

    @Test
    fun `goal reached counts nights with data`() {
        val sessions = listOf(
            SleepSessionInfo(at(26, 22, 0), at(27, 6, 30), null, emptyList(), null), // 8 h 30
            SleepSessionInfo(at(27, 23, 30), at(28, 6, 0), null, emptyList(), null), // 6 h 30
        )
        val stats = compute(sessions = sessions)
        assertEquals(2, stats.nightsWithData)
        assertEquals(1, stats.nightsMeetingGoal)
        assertEquals(450, stats.averageSleepMinutes)
    }

    @Test
    fun `nothing recorded is an empty period`() {
        val stats = compute()
        assertFalse(stats.hasAnyData)
        assertNull(stats.averageSleepMinutes)
        assertNull(stats.averageWakeMinute)
        assertNull(stats.averageSnoozes)
        assertNull(stats.averageMissionMillis)
    }

    @Test
    fun `circular mean handles midnight`() {
        assertEquals(0, WakeMath.circularMean(listOf(23 * 60 + 50, 10)))
        assertEquals(10, WakeMath.circularSpread(listOf(23 * 60 + 50, 10)))
        assertNull(WakeMath.circularSpread(listOf(400)))
        assertEquals(WakeRegularity.FAIR, SleepStatsCalculator.regularity(30))
        assertEquals(WakeRegularity.IRREGULAR, SleepStatsCalculator.regularity(90))
    }
}
