package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BedtimeScheduleTest {
    private val bangkok = ZoneId.of("Asia/Bangkok")
    private val newYork = ZoneId.of("America/New_York")

    private fun at(zone: ZoneId, y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        ZonedDateTime.of(LocalDateTime.of(y, mo, d, h, mi), zone).toInstant().toEpochMilli()

    private fun local(millis: Long, zone: ZoneId): LocalDateTime = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    private val nightly = BedtimeSettings(enabled = true, time = AlarmTime(22, 30), days = IsoDays.ALL, reminderMinutesBefore = 30)

    @Test
    fun `next bedtime and reminder are tonight before the reminder time`() {
        // Sunday 29 November 2026, 20:00.
        val now = at(bangkok, 2026, 11, 29, 20, 0)
        val upcoming = BedtimeSchedule.upcoming(nightly, now, bangkok)
        assertEquals(listOf(BedtimeTriggerKind.REMINDER, BedtimeTriggerKind.BEDTIME), upcoming.map { it.kind })
        assertEquals(LocalDateTime.of(2026, 11, 29, 22, 0), local(upcoming[0].triggerAt, bangkok))
        assertEquals(LocalDateTime.of(2026, 11, 29, 22, 30), local(upcoming[1].triggerAt, bangkok))
        assertEquals(upcoming[1].triggerAt, upcoming[0].bedtimeAt)
    }

    @Test
    fun `between reminder and bedtime the next reminder is tomorrow's`() {
        val now = at(bangkok, 2026, 11, 29, 22, 10)
        val reminder = BedtimeSchedule.nextReminder(nightly, now, bangkok)!!
        assertEquals(LocalDateTime.of(2026, 11, 30, 22, 0), local(reminder.triggerAt, bangkok))
        assertEquals(LocalDateTime.of(2026, 11, 29, 22, 30), local(BedtimeSchedule.nextBedtime(nightly, now, bangkok)!!, bangkok))
    }

    @Test
    fun `only selected days count`() {
        // Sunday to Thursday ("school nights"): Friday and Saturday are skipped.
        val schoolNights = nightly.copy(days = setOf(IsoDays.SUNDAY, IsoDays.MONDAY, IsoDays.TUESDAY, IsoDays.WEDNESDAY, IsoDays.THURSDAY))
        // Thursday 3 December 2026, 23:00 (after bedtime): next is Sunday 6 December.
        val now = at(bangkok, 2026, 12, 3, 23, 0)
        assertEquals(LocalDateTime.of(2026, 12, 6, 22, 30), local(BedtimeSchedule.nextBedtime(schoolNights, now, bangkok)!!, bangkok))
        assertEquals(LocalDateTime.of(2026, 12, 6, 22, 0), local(BedtimeSchedule.nextReminder(schoolNights, now, bangkok)!!.triggerAt, bangkok))
    }

    @Test
    fun `a bedtime after midnight belongs to its own date and its reminder may fall the day before`() {
        // Only Monday selected, bedtime 00:15, reminder 30 min before = Sunday 23:45.
        val late = BedtimeSettings(enabled = true, time = AlarmTime(0, 15), days = setOf(IsoDays.MONDAY), reminderMinutesBefore = 30)
        val now = at(bangkok, 2026, 11, 29, 20, 0) // Sunday
        assertEquals(LocalDateTime.of(2026, 11, 30, 0, 15), local(BedtimeSchedule.nextBedtime(late, now, bangkok)!!, bangkok))
        assertEquals(LocalDateTime.of(2026, 11, 29, 23, 45), local(BedtimeSchedule.nextReminder(late, now, bangkok)!!.triggerAt, bangkok))
    }

    @Test
    fun `off, no days or past every trigger gives nothing`() {
        val now = at(bangkok, 2026, 11, 29, 20, 0)
        assertTrue(BedtimeSchedule.upcoming(nightly.copy(enabled = false), now, bangkok).isEmpty())
        assertTrue(BedtimeSchedule.upcoming(nightly.copy(days = emptySet()), now, bangkok).isEmpty())
    }

    @Test
    fun `zero minutes means no separate reminder`() {
        val now = at(bangkok, 2026, 11, 29, 20, 0)
        val atBedtime = nightly.copy(reminderMinutesBefore = 0)
        assertNull(BedtimeSchedule.nextReminder(atBedtime, now, bangkok))
        assertEquals(listOf(BedtimeTriggerKind.BEDTIME), BedtimeSchedule.upcoming(atBedtime, now, bangkok).map { it.kind })
        assertEquals(BedtimeTriggerKind.BEDTIME, BedtimeSchedule.nextNotice(atBedtime, now, bangkok)!!.kind)
        assertEquals(BedtimeTriggerKind.REMINDER, BedtimeSchedule.nextNotice(nightly, now, bangkok)!!.kind)
    }

    @Test
    fun `reminder lead time is clamped`() {
        assertEquals(0, BedtimeSchedule.reminderLeadMinutes(nightly.copy(reminderMinutesBefore = -5)))
        assertEquals(BedtimeSchedule.MAX_REMINDER_MINUTES, BedtimeSchedule.reminderLeadMinutes(nightly.copy(reminderMinutesBefore = 1_000)))
    }

    @Test
    fun `bedtime in the spring-forward gap moves forward`() {
        // New York, Sunday 8 March 2026: 02:00 → 03:00. A 02:30 bedtime happens at 03:30.
        val gap = BedtimeSettings(enabled = true, time = AlarmTime(2, 30), days = IsoDays.ALL, reminderMinutesBefore = 30)
        val now = at(newYork, 2026, 3, 7, 23, 0)
        val bedtime = BedtimeSchedule.nextBedtime(gap, now, newYork)!!
        assertEquals(LocalDateTime.of(2026, 3, 8, 3, 30), local(bedtime, newYork))
        // The reminder stays exactly 30 real minutes earlier.
        val reminder = BedtimeSchedule.nextReminder(gap, now, newYork)!!
        assertEquals(30 * 60_000L, bedtime - reminder.triggerAt)
    }

    @Test
    fun `bedtime in the fall-back overlap uses the earlier offset`() {
        // New York, Sunday 1 November 2026: 01:00–02:00 happens twice. 01:30 is the first one (EDT).
        val overlap = BedtimeSettings(enabled = true, time = AlarmTime(1, 30), days = IsoDays.ALL, reminderMinutesBefore = 0)
        val now = at(newYork, 2026, 10, 31, 23, 0)
        val bedtime = BedtimeSchedule.nextBedtime(overlap, now, newYork)!!
        val expected = ZonedDateTime.of(LocalDateTime.of(2026, 11, 1, 1, 30), newYork).withEarlierOffsetAtOverlap().toInstant().toEpochMilli()
        assertEquals(expected, bedtime)
    }

    @Test
    fun `a reminder across the DST change keeps its real lead time`() {
        // Bedtime 03:30 on 8 March, just after the skipped hour; the reminder is 2 real hours before.
        val s = BedtimeSettings(enabled = true, time = AlarmTime(3, 30), days = IsoDays.ALL, reminderMinutesBefore = 120)
        val now = at(newYork, 2026, 3, 7, 22, 0)
        val reminder = BedtimeSchedule.nextReminder(s, now, newYork)!!
        // 03:30 EDT minus 2 real hours is 00:30 EST (the hour 02:00–03:00 does not exist).
        assertEquals(LocalDateTime.of(2026, 3, 8, 0, 30), local(reminder.triggerAt, newYork))
    }

    @Test
    fun `previous bedtime looks back within the night`() {
        val now = at(bangkok, 2026, 11, 30, 1, 0)
        assertEquals(LocalDateTime.of(2026, 11, 29, 22, 30), local(BedtimeSchedule.previousBedtime(nightly, now, bangkok)!!, bangkok))
    }
}
