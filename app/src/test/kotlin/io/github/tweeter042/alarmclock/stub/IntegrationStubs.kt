package io.github.tweeter042.alarmclock.stub

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

/*
 * Inert feature:integrations services for the app shell tests (TestAppGraph). The app itself uses
 * the real ones (AppGraphFactory). They never touch the network or other apps; calls that would
 * need them fail with [NotAvailableYet].
 */

internal class NoOpWeatherProvider : WeatherProvider {
    override val latest: Flow<WeatherSnapshot?> = flowOf(null)
    override suspend fun refresh(force: Boolean): Result<WeatherSnapshot> = Result.failure(NotAvailableYet("Weather"))
    override suspend fun cached(maxAgeMinutes: Int): WeatherSnapshot? = null
    override suspend fun conditionAt(atMillis: Long): Result<WeatherCondition> = Result.failure(NotAvailableYet("Weather"))
    override suspend fun searchPlaces(query: String, languageTag: String): Result<List<PlaceResult>> = Result.failure(NotAvailableYet("Weather"))
}

internal class NoOpHolidayProvider : HolidayProvider {
    override suspend fun holidayDates(from: LocalDate, to: LocalDate): Set<LocalDate> = emptySet()
    override suspend fun holidaysIn(year: Int): List<Holiday> = emptyList()
    override suspend fun importFromCalendars(): Result<Int> = Result.success(0)
}

internal class NoOpCalendarSource : CalendarSource {
    override fun hasPermission(): Boolean = false
    override suspend fun calendars(): List<CalendarInfo> = emptyList()
    override suspend fun events(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent> = emptyList()
}

internal class NoOpSpeaker : Speaker {
    override suspend fun speak(text: String, languageTag: String, ratePercent: Int, useAlarmStream: Boolean): Boolean = false
    override fun stop() = Unit
    override suspend fun isLanguageAvailable(languageTag: String): Boolean = false
}

internal class NoOpBriefingComposer : BriefingComposer {
    override suspend fun compose(alarm: Alarm, atMillis: Long, languageTag: String): Briefing =
        Briefing(spokenText = "", weather = null, events = emptyList(), quote = null, headlines = emptyList())
}

internal class NoOpQuoteProvider : QuoteProvider {
    override fun quoteOfTheDay(date: LocalDate, languageTag: String): Quote = Quote(text = "")
}

internal class NoOpNewsProvider : NewsProvider {
    override suspend fun headlines(limit: Int): Result<List<NewsHeadline>> = Result.success(emptyList())
}
