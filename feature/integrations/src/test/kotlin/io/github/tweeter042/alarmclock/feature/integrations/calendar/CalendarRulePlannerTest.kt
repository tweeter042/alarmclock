package io.github.tweeter042.alarmclock.feature.integrations.calendar

import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Now: Sunday 29 Nov 2026 07:10 Bangkok. Monday is 30 Nov. */
class CalendarRulePlannerTest {
    private val zone = TestTime.ZONE
    private val now = TestTime.NOW_MILLIS
    private val rule = CalendarAlarmRule(id = 1, minutesBefore = 60, earliest = AlarmTime(5, 0), latest = AlarmTime(11, 0))

    private fun event(id: Long, title: String, day: Int, hour: Int, minute: Int = 0, calendar: Long = 1, durationMin: Long = 60) =
        CalendarEvent(id, calendar, title, TestTime.at(2026, 11, day, hour, minute), TestTime.at(2026, 11, day, hour, minute) + durationMin * 60_000, allDay = false)

    private fun allDay(id: Long, title: String, date: String, calendar: Long = 1): CalendarEvent {
        val begin = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return CalendarEvent(id, calendar, title, begin, begin + 86_400_000, allDay = true)
    }

    @Test
    fun `alarm is minutes before the first event of the day`() {
        val events = listOf(event(2, "Standup", 30, 9, 30), event(1, "Team meeting", 30, 8, 30))
        val next = CalendarRulePlanner.nextOccurrence(rule, events, now, zone)!!
        assertEquals(TestTime.at(2026, 11, 30, 7, 30), next.alarmAt)
        assertEquals(1L, next.eventId)
        assertEquals("Team meeting", next.eventTitle)
    }

    @Test
    fun `an early alarm is raised to the earliest time`() {
        val events = listOf(event(1, "Flight", 30, 5, 30))
        assertEquals(TestTime.at(2026, 11, 30, 5, 0), CalendarRulePlanner.nextOccurrence(rule, events, now, zone)!!.alarmAt)
        val plan = CalendarRulePlanner.planFor(rule, events, LocalDate.of(2026, 11, 30), now, zone) as DayPlan.Alarm
        assertTrue(plan.raisedToEarliest)
        assertFalse(plan.inPast)
    }

    @Test
    fun `a day whose first event needs an alarm after the latest time has none`() {
        val events = listOf(event(1, "Lunch", 30, 12, 30))
        assertNull(CalendarRulePlanner.nextOccurrence(rule, events, now, zone))
        val plan = CalendarRulePlanner.planFor(rule, events, LocalDate.of(2026, 11, 30), now, zone)
        assertTrue(plan is DayPlan.TooLate)
        assertEquals(TestTime.at(2026, 11, 30, 11, 30), (plan as DayPlan.TooLate).wouldRingAt)
    }

    @Test
    fun `later events on a too-late day do not count`() {
        val events = listOf(event(1, "Late start", 30, 12, 30), event(2, "Later", 30, 14))
        assertNull(CalendarRulePlanner.nextOccurrence(rule, events, now, zone))
    }

    @Test
    fun `only the first matching event counts even if it is in the past`() {
        // Today 06:00 (alarm 05:00, passed) – the rule moves on to tomorrow, never to today's second event.
        val events = listOf(event(1, "Run", 29, 6), event(2, "Brunch", 29, 10), event(3, "Work", 30, 9))
        val next = CalendarRulePlanner.nextOccurrence(rule, events, now, zone)!!
        assertEquals(3L, next.eventId)
        val today = CalendarRulePlanner.planFor(rule, events, LocalDate.of(2026, 11, 29), now, zone) as DayPlan.Alarm
        assertEquals(1L, today.event.id)
        assertTrue(today.inPast)
    }

    @Test
    fun `keyword, calendars and days filter events`() {
        val events = listOf(event(1, "Dentist", 30, 8), event(2, "Weekly MEETING", 30, 9, calendar = 2), event(3, "Meeting", 30, 10, calendar = 3))
        val keyword = rule.copy(keyword = " meeting ")
        assertEquals(2L, CalendarRulePlanner.nextOccurrence(keyword, events, now, zone)!!.eventId)
        val onlyCalendar3 = keyword.copy(calendarIds = listOf(3L))
        assertEquals(3L, CalendarRulePlanner.nextOccurrence(onlyCalendar3, events, now, zone)!!.eventId)
        val weekendsOnly = rule.copy(days = IsoDays.WEEKEND)
        assertNull("Monday is not a weekend day", CalendarRulePlanner.nextOccurrence(weekendsOnly, events, now, zone))
        assertTrue(CalendarRulePlanner.planFor(weekendsOnly, events, LocalDate.of(2026, 11, 30), now, zone) is DayPlan.DayNotSelected)
        assertTrue(CalendarRulePlanner.planFor(rule.copy(keyword = "yoga"), events, LocalDate.of(2026, 11, 30), now, zone) is DayPlan.NoEvents)
    }

    @Test
    fun `all-day events count at local midnight unless ignored`() {
        val events = listOf(allDay(1, "Holiday", "2026-11-30"), event(2, "Meeting", 30, 9))
        assertEquals(2L, CalendarRulePlanner.nextOccurrence(rule, events, now, zone)!!.eventId)
        val counting = rule.copy(ignoreAllDayEvents = false)
        val next = CalendarRulePlanner.nextOccurrence(counting, events, now, zone)!!
        assertEquals(1L, next.eventId)
        assertTrue(next.eventAllDay)
        assertEquals("midnight minus 60 min is raised to 05:00", TestTime.at(2026, 11, 30, 5, 0), next.alarmAt)
    }

    @Test
    fun `no bounds, disabled rules, no days and the horizon`() {
        val open = rule.copy(earliest = null, latest = null, minutesBefore = 0)
        val events = listOf(event(1, "Night shift", 30, 23))
        assertEquals(TestTime.at(2026, 11, 30, 23), CalendarRulePlanner.nextOccurrence(open, events, now, zone)!!.alarmAt)
        assertNull(CalendarRulePlanner.nextOccurrence(open.copy(enabled = false), events, now, zone))
        assertNull(CalendarRulePlanner.nextOccurrence(open.copy(days = emptySet()), events, now, zone))
        val farAway = listOf(CalendarEvent(9, 1, "Far", TestTime.at(2026, 12, 3, 9), TestTime.at(2026, 12, 3, 10), false))
        assertNull("beyond 48 h", CalendarRulePlanner.nextOccurrence(open, farAway, now, zone))
        assertTrue("planFor ignores enabled", CalendarRulePlanner.planFor(open.copy(enabled = false), events, LocalDate.of(2026, 11, 30), now, zone) is DayPlan.Alarm)
    }

    @Test
    fun `handled occurrences are skipped`() {
        val events = listOf(event(1, "A", 30, 8))
        val handled = TestTime.at(2026, 11, 30, 7)
        assertNull(CalendarRulePlanner.nextOccurrence(rule, events, now, zone) { it == handled })
    }

    @Test
    fun `the query window covers today through the end of the horizon's last day`() {
        val window = CalendarRulePlanner.queryWindow(now, zone)
        assertEquals(TestTime.at(2026, 11, 29, 0), window.first)
        assertEquals(TestTime.at(2026, 12, 2, 0), window.last + 1)
    }
}
