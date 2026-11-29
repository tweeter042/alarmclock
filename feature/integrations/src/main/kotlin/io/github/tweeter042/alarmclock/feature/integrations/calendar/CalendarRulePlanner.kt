package io.github.tweeter042.alarmclock.feature.integrations.calendar

import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** The alarm a calendar rule generates for one event. */
data class CalendarOccurrence(
    val ruleId: Long,
    /** When the alarm rings (epoch millis). */
    val alarmAt: Long,
    val eventId: Long,
    val eventTitle: String,
    val eventBegin: Long,
    val eventAllDay: Boolean,
)

/** What a rule does on one day (the editor's "today / tomorrow" preview). */
sealed interface DayPlan {
    val day: LocalDate

    /** The day of week is not selected in the rule. */
    data class DayNotSelected(override val day: LocalDate) : DayPlan

    /** No event matches the rule's calendars, keyword and all-day setting. */
    data class NoEvents(override val day: LocalDate) : DayPlan

    /** The first matching event would need an alarm later than the rule's latest time. */
    data class TooLate(override val day: LocalDate, val event: CalendarEvent, val wouldRingAt: Long) : DayPlan

    /**
     * The alarm of the day. [raisedToEarliest]: `begin - minutesBefore` was earlier than the
     * rule's earliest time and was moved to it. [inPast]: the time has already passed today.
     */
    data class Alarm(
        override val day: LocalDate,
        val event: CalendarEvent,
        val alarmAt: Long,
        val raisedToEarliest: Boolean,
        val inPast: Boolean,
    ) : DayPlan
}

/**
 * Pure selection of the alarm a [CalendarAlarmRule] generates — the same semantics as the engine's
 * own copy (core:alarm `schedule/CalendarAlarmPlanner`), so the editor previews exactly what will
 * ring.
 *
 * Per local day D (today first, at most [HORIZON_MILLIS] ahead):
 * - D's ISO day of week must be in [CalendarAlarmRule.days].
 * - Candidate events begin on day D (local time; all-day events count for their own date and
 *   "begin" at local midnight), their title contains [CalendarAlarmRule.keyword]
 *   (case-insensitive, blank = any), their calendar is in [CalendarAlarmRule.calendarIds]
 *   (empty = any), and all-day events are skipped when [CalendarAlarmRule.ignoreAllDayEvents].
 * - Only the FIRST candidate of the day counts. Its alarm is `begin - minutesBefore`, raised to
 *   [CalendarAlarmRule.earliest] on day D if earlier. If it would be later than
 *   [CalendarAlarmRule.latest] on day D, the day has no alarm (later events would be even later).
 * - The alarm must be in the future and within the horizon, otherwise the next day is tried.
 */
object CalendarRulePlanner {
    const val HORIZON_MILLIS: Long = 48L * 60 * 60 * 1000

    /** Range of events to request so [nextOccurrence] and [planFor] see every day they may need. */
    fun queryWindow(now: Long, zone: ZoneId, horizonMillis: Long = HORIZON_MILLIS): LongRange {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val lastDay = Instant.ofEpochMilli(now + horizonMillis).atZone(zone).toLocalDate()
        val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = lastDay.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return from until to
    }

    fun nextOccurrence(
        rule: CalendarAlarmRule,
        events: List<CalendarEvent>,
        now: Long,
        zone: ZoneId,
        horizonMillis: Long = HORIZON_MILLIS,
        isHandled: (alarmAt: Long) -> Boolean = { false },
    ): CalendarOccurrence? {
        if (!rule.enabled || rule.days.isEmpty()) return null
        val horizon = now + horizonMillis
        val byDay = candidatesByDay(rule, events, zone)
        var day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val lastDay = Instant.ofEpochMilli(horizon).atZone(zone).toLocalDate()
        while (!day.isAfter(lastDay)) {
            if (day.dayOfWeek.value in rule.days) {
                val first = byDay[day]?.let(::firstOf)
                if (first != null) {
                    val alarmAt = alarmTimeFor(rule, day, first.second, zone).first
                    if (alarmAt != null) {
                        if (alarmAt > horizon) return null
                        if (alarmAt > now && !isHandled(alarmAt)) {
                            val event = first.first
                            return CalendarOccurrence(rule.id, alarmAt, event.id, event.title, event.begin, event.allDay)
                        }
                    }
                }
            }
            day = day.plusDays(1)
        }
        return null
    }

    /**
     * What [rule] does on [day], for the editor preview. Unlike [nextOccurrence] it ignores
     * whether the rule is enabled, so a rule can be previewed before it is switched on.
     */
    fun planFor(rule: CalendarAlarmRule, events: List<CalendarEvent>, day: LocalDate, now: Long, zone: ZoneId): DayPlan {
        if (day.dayOfWeek.value !in rule.days) return DayPlan.DayNotSelected(day)
        val first = candidatesByDay(rule, events, zone)[day]?.let(::firstOf) ?: return DayPlan.NoEvents(day)
        val (event, begin) = first
        val (alarmAt, raised) = alarmTimeFor(rule, day, begin, zone)
        if (alarmAt == null) {
            val unclamped = begin.minusMinutes(rule.minutesBefore.coerceAtLeast(0).toLong()).toInstant().toEpochMilli()
            return DayPlan.TooLate(day, event, unclamped)
        }
        return DayPlan.Alarm(day, event, alarmAt, raisedToEarliest = raised, inPast = alarmAt <= now)
    }

    private fun candidatesByDay(rule: CalendarAlarmRule, events: List<CalendarEvent>, zone: ZoneId): Map<LocalDate, List<Pair<CalendarEvent, ZonedDateTime>>> {
        val keyword = rule.keyword.trim()
        return events
            .filter { event ->
                (!rule.ignoreAllDayEvents || !event.allDay) &&
                    (keyword.isEmpty() || event.title.contains(keyword, ignoreCase = true)) &&
                    (rule.calendarIds.isEmpty() || event.calendarId in rule.calendarIds)
            }
            .map { it to localBegin(it, zone) }
            .groupBy { it.second.toLocalDate() }
    }

    private fun firstOf(candidates: List<Pair<CalendarEvent, ZonedDateTime>>): Pair<CalendarEvent, ZonedDateTime>? =
        candidates.minWithOrNull(compareBy<Pair<CalendarEvent, ZonedDateTime>>({ it.second.toInstant() }, { it.first.id }))

    /**
     * Alarm time for an event beginning at [begin] on [day] (null if later than `latest`) and
     * whether it was raised to `earliest`.
     */
    private fun alarmTimeFor(rule: CalendarAlarmRule, day: LocalDate, begin: ZonedDateTime, zone: ZoneId): Pair<Long?, Boolean> {
        var alarm = begin.minusMinutes(rule.minutesBefore.coerceAtLeast(0).toLong())
        var raised = false
        rule.earliest?.let { earliest ->
            val bound = ZonedDateTime.of(day, earliest.toLocalTime(), zone)
            if (alarm.isBefore(bound)) {
                alarm = bound
                raised = true
            }
        }
        rule.latest?.let { latest ->
            val bound = ZonedDateTime.of(day, latest.toLocalTime(), zone)
            if (alarm.isAfter(bound)) return null to raised
        }
        return alarm.toInstant().toEpochMilli() to raised
    }

    /**
     * Local begin of an event. CalendarContract stores all-day events at UTC midnight of their date;
     * they are treated as beginning at local midnight of that date.
     */
    fun localBegin(event: CalendarEvent, zone: ZoneId): ZonedDateTime =
        if (event.allDay) {
            val date = Instant.ofEpochMilli(event.begin).atOffset(ZoneOffset.UTC).toLocalDate()
            ZonedDateTime.of(date, LocalTime.MIDNIGHT, zone)
        } else {
            Instant.ofEpochMilli(event.begin).atZone(zone)
        }
}
