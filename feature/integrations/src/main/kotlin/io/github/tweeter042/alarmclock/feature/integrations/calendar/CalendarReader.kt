package io.github.tweeter042.alarmclock.feature.integrations.calendar

import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource

/**
 * A [CalendarSource] that tells a calendar it could not read apart from one without events:
 * [CalendarSource.events] never fails and answers both with an empty list.
 */
interface CalendarReader {
    /**
     * Instances overlapping [fromMillis, toMillis) (empty [calendarIds] = all visible calendars),
     * or null when the calendar could not be read: no READ_CALENDAR permission, or the calendar
     * provider is unavailable (e.g. before the first unlock) or failing.
     */
    suspend fun readEvents(fromMillis: Long, toMillis: Long, calendarIds: List<Long> = emptyList()): List<CalendarEvent>?
}

/**
 * The events of [fromMillis, toMillis) in all visible calendars, or null when the calendar could
 * not be read (see [CalendarReader.readEvents]). Without READ_CALENDAR nothing is read. A source
 * that cannot report failures counts every answer as read.
 */
internal suspend fun CalendarSource.eventsIfReadable(fromMillis: Long, toMillis: Long): List<CalendarEvent>? = when {
    !hasPermission() -> null
    this is CalendarReader -> readEvents(fromMillis, toMillis)
    else -> events(fromMillis, toMillis)
}
