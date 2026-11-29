package io.github.tweeter042.alarmclock.feature.integrations.calendar

import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.feature.integrations.common.JsonFileStore
import kotlinx.serialization.Serializable

/** Events of a time range as last read from the calendar. */
@Serializable
internal data class CachedEvents(
    val fetchedAt: Long,
    val fromMillis: Long,
    val toMillis: Long,
    val events: List<CalendarEvent> = emptyList(),
)

/**
 * The upcoming events (about a day and a half), refreshed before every alarm (prefetch hook) and
 * whenever the briefing reads the calendar. The calendar provider is not available before the
 * first unlock after a reboot, so the briefing falls back to this copy; it lives in
 * device-protected storage and only ever holds the next 36 hours.
 */
class CalendarEventCache internal constructor(private val store: JsonFileStore<CachedEvents>) {

    suspend fun save(fromMillis: Long, toMillis: Long, events: List<CalendarEvent>, now: Long) {
        val kept = events.filter { it.end > fromMillis && it.begin < toMillis }
        store.write(CachedEvents(fetchedAt = now, fromMillis = fromMillis, toMillis = toMillis, events = kept))
    }

    /**
     * Cached events overlapping [fromMillis, toMillis) if the cache covers that range and is not
     * older than [maxAgeMillis]; otherwise null (unknown, not "no events").
     */
    suspend fun eventsBetween(fromMillis: Long, toMillis: Long, now: Long, maxAgeMillis: Long = MAX_AGE_MILLIS): List<CalendarEvent>? {
        val cached = store.read() ?: return null
        if (now - cached.fetchedAt !in -SKEW_MILLIS..maxAgeMillis) return null
        if (cached.fromMillis > fromMillis || cached.toMillis < toMillis) return null
        return cached.events.filter { it.end > fromMillis && it.begin < toMillis }
    }

    suspend fun clear() = store.write(null)

    companion object {
        const val WINDOW_MILLIS: Long = 36L * 60 * 60 * 1000
        const val MAX_AGE_MILLIS: Long = 24L * 60 * 60 * 1000
        private const val SKEW_MILLIS: Long = 5L * 60 * 1000
    }
}
