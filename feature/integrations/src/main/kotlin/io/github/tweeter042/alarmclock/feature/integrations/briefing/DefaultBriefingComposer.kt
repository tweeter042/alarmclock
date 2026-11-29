package io.github.tweeter042.alarmclock.feature.integrations.briefing

import android.content.Context
import android.os.UserManager
import android.text.format.DateFormat
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.ui.format.FormatOptions
import io.github.tweeter042.alarmclock.core.ui.format.ResourceFormatStrings
import io.github.tweeter042.alarmclock.core.ui.format.TimeFormatter
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarEventCache
import io.github.tweeter042.alarmclock.feature.integrations.calendar.eventsIfReadable
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import io.github.tweeter042.alarmclock.feature.integrations.common.localizedContext
import io.github.tweeter042.alarmclock.feature.integrations.common.orNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId

/**
 * [BriefingComposer]: gathers weather, today's events, the quote and headlines in parallel —
 * cached data first, every source with its own time limit, a failing source simply left out —
 * and turns them into natural sentences with [BriefingText] in the requested language.
 *
 * Works in Direct Boot: weather comes from its device-protected cache, events from the
 * [CalendarEventCache] filled before the alarm (the calendar provider needs an unlocked phone).
 *
 * [Briefing.eventsAvailable] is false when today's events are unknown: no READ_CALENDAR
 * permission, or the calendar could not be read (provider unavailable or failing, too slow) and
 * there is no recent prefetched copy. Then the events list is empty and the briefing says nothing
 * about the calendar; true means the list is today's events — possibly none.
 */
class DefaultBriefingComposer internal constructor(
    context: Context,
    private val settings: SettingsRepository,
    private val weather: WeatherProvider,
    private val calendar: CalendarSource,
    private val calendarCache: CalendarEventCache,
    private val quotes: QuoteProvider,
    private val news: NewsProvider,
    private val clock: IntegrationClock = IntegrationClock.System,
    private val isUserUnlocked: () -> Boolean = defaultUnlocked(context),
) : BriefingComposer {
    private val appContext = context.applicationContext ?: context
    private val log = IntegLog.briefing

    override suspend fun compose(alarm: Alarm, atMillis: Long, languageTag: String): Briefing = coroutineScope {
        val prefs = withTimeoutOrNull(SETTINGS_TIMEOUT_MILLIS) { orNull(log, "Reading settings") { settings.current() } } ?: AppSettings()
        val zone = clock.zone()
        val wantsQuote = alarm.briefing.includeQuote || prefs.morning.quotesEnabled
        val weatherJob = async { if (prefs.weather.enabled) orNull(log, "Weather") { weatherSnapshot() } else null }
        val eventsJob = async { orNull(log, "Calendar") { todaysEvents(atMillis, zone) } }
        val quoteJob = async { if (wantsQuote) orNull(log, "Quote") { quote(atMillis, zone, languageTag) } else null }
        val newsJob = async { if (prefs.morning.newsFeedUrl.isNotBlank()) orNull(log, "News") { headlines() }.orEmpty() else emptyList() }

        val snapshot = weatherJob.await()
        val events = eventsJob.await()
        val quote = quoteJob.await()
        val headlines = newsJob.await()
        val input = BriefingInput(
            alarm = alarm,
            atMillis = atMillis,
            zone = zone,
            temperatureUnit = prefs.region.temperatureUnit,
            weather = snapshot,
            events = events,
            quote = quote,
        )
        val text = orNull(log, "Briefing text") { text(input, prefs, languageTag) }.orEmpty()
        Briefing(
            spokenText = text,
            weather = snapshot,
            events = events.orEmpty(),
            quote = quote,
            headlines = headlines,
            eventsAvailable = events != null,
        )
    }

    /** A snapshot of at most 3 h, refreshed (bounded) when the cache is older. */
    private suspend fun weatherSnapshot(): WeatherSnapshot? {
        weather.cached(WEATHER_MAX_AGE_MINUTES)?.let { return it }
        val fresh = withTimeoutOrNull(WEATHER_TIMEOUT_MILLIS) { weather.refresh().getOrNull() }
        return fresh ?: weather.cached(WEATHER_MAX_AGE_MINUTES)
    }

    /**
     * Today's remaining events; null if they are unknown: the calendar may not be read, or it
     * could not be read now (locked, provider failing, too slow) and nothing recent is cached.
     */
    private suspend fun todaysEvents(atMillis: Long, zone: ZoneId): List<CalendarEvent>? {
        if (!calendar.hasPermission()) return null
        val now = clock.now()
        val day = Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate()
        val endOfDay = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        if (isUserUnlocked()) {
            val from = minOf(now, atMillis) - CACHE_LOOKBACK_MILLIS
            val to = maxOf(endOfDay, now + CalendarEventCache.WINDOW_MILLIS)
            val live = withTimeoutOrNull(CALENDAR_TIMEOUT_MILLIS) { calendar.eventsIfReadable(from, to) }
            if (live != null) {
                orNull(log, "Caching events") { calendarCache.save(from, to, live, now) }
                return BriefingText.eventsOfDay(live, atMillis, zone)
            }
        }
        val cached = calendarCache.eventsBetween(atMillis, endOfDay, now) ?: return null
        return BriefingText.eventsOfDay(cached, atMillis, zone)
    }

    private suspend fun quote(atMillis: Long, zone: ZoneId, languageTag: String): Quote? = withContext(Dispatchers.IO) {
        quotes.quoteOfTheDay(Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate(), languageTag).takeIf { it.text.isNotBlank() }
    }

    private suspend fun headlines(): List<NewsHeadline>? =
        withTimeoutOrNull(NEWS_TIMEOUT_MILLIS) { news.headlines(MAX_HEADLINES).getOrNull() }

    private fun text(input: BriefingInput, prefs: AppSettings, languageTag: String): String {
        val localized = appContext.localizedContext(languageTag)
        val resources = localized.resources
        val options = FormatOptions.resolve(
            region = prefs.region.copy(numerals = NumeralStyle.ARABIC),
            locale = resources.configuration.locales[0],
            systemUses24h = DateFormat.is24HourFormat(appContext),
        )
        return BriefingText(resources, TimeFormatter(ResourceFormatStrings(resources), options)).build(input)
    }

    private companion object {
        const val SETTINGS_TIMEOUT_MILLIS = 1_500L
        const val WEATHER_MAX_AGE_MINUTES = 180
        const val WEATHER_TIMEOUT_MILLIS = 4_000L
        const val CALENDAR_TIMEOUT_MILLIS = 2_500L
        const val NEWS_TIMEOUT_MILLIS = 3_500L
        const val MAX_HEADLINES = 5
        const val CACHE_LOOKBACK_MILLIS = 12L * 60 * 60 * 1000

        fun defaultUnlocked(context: Context): () -> Boolean {
            val app = context.applicationContext ?: context
            return { runCatching { app.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true }.getOrDefault(true) }
        }
    }
}
