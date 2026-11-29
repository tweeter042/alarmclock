package io.github.tweeter042.alarmclock.feature.sleep.calculator

import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepCyclesTest {
    private val zone = ZoneId.of("Asia/Bangkok")
    private fun at(d: Int, h: Int, m: Int, s: Int = 0): Long = ZonedDateTime.of(LocalDateTime.of(2026, 11, d, h, m, s), zone).toInstant().toEpochMilli()
    private fun local(millis: Long, z: ZoneId = zone): LocalDateTime = Instant.ofEpochMilli(millis).atZone(z).toLocalDateTime()

    @Test
    fun `sleep now suggests the ends of 4, 5 and 6 cycles after falling asleep`() {
        val suggestions = SleepCycles.wakeTimes(bedAt = at(29, 22, 45), fallAsleepMinutes = 15, goalMinutes = 480)
        assertEquals(listOf(4, 5, 6), suggestions.map { it.cycles })
        assertEquals(
            listOf(LocalDateTime.of(2026, 11, 30, 5, 0), LocalDateTime.of(2026, 11, 30, 6, 30), LocalDateTime.of(2026, 11, 30, 8, 0)),
            suggestions.map { local(it.at) },
        )
        assertEquals(listOf(360, 450, 540), suggestions.map { it.sleepMinutes })
    }

    @Test
    fun `seconds are dropped so the alarm time is exact to the minute`() {
        val suggestions = SleepCycles.wakeTimes(bedAt = at(29, 22, 45, 37), fallAsleepMinutes = 0, goalMinutes = 480)
        assertEquals(LocalDateTime.of(2026, 11, 30, 4, 45), local(suggestions.first().at))
    }

    @Test
    fun `the recommendation is closest to the goal, preferring more sleep on a tie`() {
        // Goal 8 h: 7.5 h (5 cycles) and 9 h (6 cycles) are 30 and 60 min away -> 5 cycles.
        assertEquals(5, SleepCycles.wakeTimes(at(29, 22, 0), 15, 480).single { it.recommended }.cycles)
        // Goal 8 h 15 min: 7.5 h and 9 h are both 45 min away -> the longer one.
        assertEquals(6, SleepCycles.wakeTimes(at(29, 22, 0), 15, 495).single { it.recommended }.cycles)
        // Goal 6 h: 4 cycles.
        assertEquals(4, SleepCycles.wakeTimes(at(29, 22, 0), 15, 360).single { it.recommended }.cycles)
    }

    @Test
    fun `wake up at gives bedtimes, earliest first, minus the time to fall asleep`() {
        val wake = at(30, 6, 30)
        val suggestions = SleepCycles.bedtimes(wake, fallAsleepMinutes = 15, now = at(29, 20, 0), goalMinutes = 480)
        assertEquals(listOf(6, 5, 4), suggestions.map { it.cycles })
        assertEquals(
            listOf(LocalDateTime.of(2026, 11, 29, 21, 15), LocalDateTime.of(2026, 11, 29, 22, 45), LocalDateTime.of(2026, 11, 30, 0, 15)),
            suggestions.map { local(it.at) },
        )
        assertTrue(suggestions.all { it.available })
    }

    @Test
    fun `bedtimes already past are unavailable and never recommended`() {
        val wake = at(30, 6, 30)
        val suggestions = SleepCycles.bedtimes(wake, 15, now = at(29, 23, 0), goalMinutes = 540)
        assertFalse(suggestions[0].available)
        assertFalse(suggestions[1].available)
        assertTrue(suggestions[2].available)
        // 9 h would be the goal, but only 4 cycles are still possible.
        assertEquals(4, suggestions.single { it.recommended }.cycles)
    }

    @Test
    fun `cycles are real time across daylight saving`() {
        val ny = ZoneId.of("America/New_York")
        // Fall asleep 23:00 on 7 March 2026; the clocks skip 02:00 → 03:00 that night.
        val bed = ZonedDateTime.of(LocalDateTime.of(2026, 3, 7, 23, 0), ny).toInstant().toEpochMilli()
        val four = SleepCycles.wakeTimes(bed, 0, 480).first { it.cycles == 4 }
        // 6 real hours later is 06:00 EDT on the wall clock.
        assertEquals(LocalDateTime.of(2026, 3, 8, 6, 0), local(four.at, ny))
        assertEquals(6 * 3_600_000L, four.at - bed)
    }

    @Test
    fun `next occurrence is today if still ahead, else tomorrow`() {
        assertEquals(LocalDateTime.of(2026, 11, 29, 23, 0), local(SleepCycles.nextOccurrence(AlarmTime(23, 0), at(29, 20, 0), zone)))
        assertEquals(LocalDateTime.of(2026, 11, 30, 6, 30), local(SleepCycles.nextOccurrence(AlarmTime(6, 30), at(29, 20, 0), zone)))
        assertEquals(LocalDateTime.of(2026, 11, 30, 20, 0), local(SleepCycles.nextOccurrence(AlarmTime(20, 0), at(29, 20, 0), zone)))
    }

    @Test
    fun `time of a suggestion for the alarm editor`() {
        assertEquals(AlarmTime(6, 30), SleepCycles.timeOf(at(30, 6, 30), zone))
    }
}
