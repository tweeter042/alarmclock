package io.github.tweeter042.alarmclock.feature.integrations.calendar

import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import java.io.IOException

/** The calendar could not be read (provider unavailable or failing); not the same as "no events". */
class CalendarUnreadableException : IOException("The calendar could not be read")

/**
 * [source] for callers that must not mistake an unreadable calendar for an empty one, such as the
 * alarm engine's calendar alarms: [events] throws [CalendarUnreadableException] when [reader]
 * cannot read the calendar (e.g. before the first unlock), so the engine keeps the calendar alarms
 * it planned before instead of dropping them. Everything else is [source]'s answer.
 */
internal class StrictCalendarSource(
    private val source: CalendarSource,
    private val reader: CalendarReader,
) : CalendarSource {
    override fun hasPermission(): Boolean = source.hasPermission()

    override suspend fun calendars(): List<CalendarInfo> = source.calendars()

    override suspend fun events(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent> =
        reader.readEvents(fromMillis, toMillis, calendarIds) ?: throw CalendarUnreadableException()
}
