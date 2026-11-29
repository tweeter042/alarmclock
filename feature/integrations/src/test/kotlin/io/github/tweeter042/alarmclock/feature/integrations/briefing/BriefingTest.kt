package io.github.tweeter042.alarmclock.feature.integrations.briefing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.MorningSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.settings.YearStyle
import io.github.tweeter042.alarmclock.core.ui.format.FormatOptions
import io.github.tweeter042.alarmclock.core.ui.format.ResourceFormatStrings
import io.github.tweeter042.alarmclock.core.ui.format.TimeFormatter
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CachedEvents
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarEventCache
import io.github.tweeter042.alarmclock.feature.integrations.common.JsonFileStore
import io.github.tweeter042.alarmclock.feature.integrations.common.localizedContext
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeCalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeClock
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeNews
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeQuotes
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeWeatherProvider
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

private val context: Context get() = ApplicationProvider.getApplicationContext()

private val weather = WeatherSnapshot(
    temperatureC = 26.4,
    apparentTemperatureC = 29.8,
    condition = WeatherCondition.PARTLY_CLOUDY,
    weatherCode = 2,
    highC = 32.6,
    lowC = 23.1,
    precipitationChance = 85,
    placeName = "Bangkok",
    fetchedAt = TestTime.NOW_MILLIS,
)

private fun allDay(id: Long, title: String, date: String): CalendarEvent {
    val begin = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    return CalendarEvent(id, 1, title, begin, begin + 86_400_000, allDay = true)
}

private fun timed(id: Long, title: String, hour: Int, minute: Int = 0) =
    CalendarEvent(id, 1, title, TestTime.at(2026, 11, 29, hour, minute), TestTime.at(2026, 11, 29, hour + 1, minute), allDay = false)

private val events = listOf(
    timed(2, "Team meeting", 9),
    allDay(1, "Mum's birthday", "2026-11-29"),
    timed(3, "Lunch with Ann", 12, 30),
    timed(4, "Dentist", 15),
)

private val everything = Alarm(
    label = "Gym",
    briefing = BriefingConfig(enabled = true, includeQuote = true),
)

private fun text(language: String, region: RegionSettings = RegionSettings(timeFormat = TimeFormatPref.H24)): BriefingText {
    val resources = context.localizedContext(language).resources
    val options = FormatOptions.resolve(region.copy(numerals = NumeralStyle.ARABIC), Locale.forLanguageTag(language), systemUses24h = true)
    return BriefingText(resources, TimeFormatter(ResourceFormatStrings(resources), options))
}

private fun input(alarm: Alarm = everything, unit: TemperatureUnit = TemperatureUnit.CELSIUS, list: List<CalendarEvent>? = events) = BriefingInput(
    alarm = alarm,
    atMillis = TestTime.at(2026, 11, 29, 7, 30),
    zone = TestTime.ZONE,
    temperatureUnit = unit,
    weather = weather,
    events = list,
    quote = Quote("Small steps still move you forward."),
)

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BriefingTextTest {

    @Test
    fun `english briefing reads naturally`() {
        assertEquals(
            "Good morning. It’s 07:30. Today is Sunday, 29 November 2026. This alarm is for Gym. " +
                "In Bangkok it’s 26 degrees and partly cloudy right now. Today’s high is 33 and the low is 23 degrees. " +
                "The chance of rain is 85 percent. You have 4 events today. All day, Mum's birthday. At 09:00, Team meeting. " +
                "At 12:30, Lunch with Ann. And one more. Today’s thought: Small steps still move you forward. Have a great day!",
            text("en").build(input()),
        )
    }

    @Test
    fun `12-hour clock, fahrenheit and a quiet calendar`() {
        val spoken = text("en", RegionSettings(timeFormat = TimeFormatPref.H12)).build(input(unit = TemperatureUnit.FAHRENHEIT, list = emptyList()))
        assertTrue(spoken, spoken.contains("It’s 7:30 AM."))
        assertTrue(spoken, spoken.contains("it’s 80 degrees"))
        assertTrue(spoken, spoken.contains("Today’s high is 91 and the low is 74 degrees."))
        assertTrue(spoken, spoken.contains("Your calendar is clear today."))
    }

    @Test
    fun `thai briefing says the time in words and the buddhist year`() {
        val spoken = text("th", RegionSettings(yearStyle = YearStyle.BUDDHIST, numerals = NumeralStyle.THAI)).build(input())
        assertTrue(spoken, spoken.startsWith("อรุณสวัสดิ์ ขณะนี้เวลา 7 นาฬิกา 30 นาที วันนี้ตรงกับวัน"))
        assertTrue(spoken, spoken.contains("29 พฤศจิกายน 2569"))
        assertTrue(spoken, spoken.contains("ปลุกนี้สำหรับ Gym"))
        assertTrue(spoken, spoken.contains("ตอนนี้ที่Bangkok อุณหภูมิ 26 องศา มีเมฆบางส่วน"))
        assertTrue(spoken, spoken.contains("วันนี้อุณหภูมิสูงสุด 33 องศา ต่ำสุด 23 องศา"))
        assertTrue(spoken, spoken.contains("มีโอกาสฝนตก 85 เปอร์เซ็นต์"))
        assertTrue(spoken, spoken.contains("วันนี้มีนัดหมาย 4 รายการ ทั้งวัน Mum's birthday เวลา 9 นาฬิกาตรง Team meeting เวลา 12 นาฬิกา 30 นาที Lunch with Ann และอีก 1 รายการ"))
        assertTrue(spoken, spoken.endsWith("ขอให้เป็นวันที่ดีนะ"))
        assertFalse("speech uses Arabic digits", spoken.any { it in '๐'..'๙' })
    }

    @Test
    fun `switched-off parts are left out`() {
        val minimal = everything.copy(
            label = "",
            briefing = BriefingConfig(enabled = true, includeTime = false, includeDate = false, includeWeather = false, includeCalendar = false),
        )
        assertEquals("Good morning. Have a great day!", text("en").build(input(alarm = minimal)))
        val unknownCalendar = text("en").build(input(list = null))
        assertFalse(unknownCalendar.contains("calendar"))
        assertFalse(unknownCalendar.contains("event"))
    }

    @Test
    fun `greetings follow the time of day`() {
        val en = text("en")
        assertEquals("Good morning.", en.greeting(6))
        assertEquals("Good afternoon.", en.greeting(13))
        assertEquals("Good evening.", en.greeting(19))
        assertEquals("Hello.", en.greeting(2))
        assertEquals("สวัสดีตอนบ่าย", text("th").greeting(15))
    }

    @Test
    fun `events of the day include ongoing and all-day ones only`() {
        val at = TestTime.at(2026, 11, 29, 9, 30)
        val tomorrow = CalendarEvent(9, 1, "Tomorrow", TestTime.at(2026, 11, 30, 9), TestTime.at(2026, 11, 30, 10), false)
        val yesterdayAllDay = allDay(8, "Yesterday", "2026-11-28")
        val day = BriefingText.eventsOfDay(events + tomorrow + yesterdayAllDay + timed(5, "Breakfast", 7), at, TestTime.ZONE)
        assertEquals(listOf(2L, 1L, 3L, 4L), day.map { it.id })
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DefaultBriefingComposerTest {

    private val folder = java.nio.file.Files.createTempDirectory("integ-test").toFile().apply { deleteOnExit() }

    private val clock = FakeClock(now = TestTime.at(2026, 11, 29, 7, 30))
    private val settings = FakeSettingsRepository(AppSettings(region = RegionSettings(timeFormat = TimeFormatPref.H24), morning = MorningSettings(newsFeedUrl = "https://news.example.com/rss")))
    private val weatherProvider = FakeWeatherProvider(snapshot = weather)
    private val calendar = FakeCalendarSource(eventList = events)
    private val cache = CalendarEventCache(JsonFileStore(folder.resolve("events.json"), CachedEvents.serializer()))
    private val news = FakeNews(Result.success(listOf(NewsHeadline("Rain later today"), NewsHeadline("Trains on time"))))
    private var unlocked = true

    private fun composer() = DefaultBriefingComposer(context, settings, weatherProvider, calendar, cache, FakeQuotes(), news, clock) { unlocked }

    @Test
    fun `gathers every source and speaks the briefing`() = runTest {
        val briefing = composer().compose(everything, clock.now, "en")
        assertEquals(weather, briefing.weather)
        assertEquals(listOf(2L, 1L, 3L, 4L), briefing.events.map { it.id })
        assertEquals("Small steps still move you forward.", briefing.quote?.text)
        assertEquals(2, briefing.headlines.size)
        assertTrue(briefing.spokenText, briefing.spokenText.startsWith("Good morning. It’s 07:30."))
        assertEquals("cached weather first", 0, weatherProvider.refreshCalls)
        assertTrue(briefing.eventsAvailable)
    }

    @Test
    fun `a calendar without events today is read, not unknown`() = runTest {
        calendar.eventList = emptyList()
        val briefing = composer().compose(everything, clock.now, "en")
        assertTrue(briefing.eventsAvailable)
        assertTrue(briefing.events.isEmpty())
        assertTrue(briefing.spokenText, briefing.spokenText.contains("Your calendar is clear today."))
    }

    @Test
    fun `without calendar permission the events are unknown`() = runTest {
        calendar.permission = false
        val briefing = composer().compose(everything, clock.now, "en")
        assertFalse(briefing.eventsAvailable)
        assertTrue(briefing.events.isEmpty())
        assertFalse(briefing.spokenText, briefing.spokenText.contains("calendar is clear"))
        assertFalse(briefing.spokenText, briefing.spokenText.contains("event"))
        assertEquals("the calendar is not asked", 0, calendar.eventQueries)
    }

    @Test
    fun `a failing calendar provider makes the events unknown, not empty`() = runTest {
        calendar.readable = false
        val briefing = composer().compose(everything, clock.now, "en")
        assertFalse(briefing.eventsAvailable)
        assertTrue(briefing.events.isEmpty())
        assertFalse(briefing.spokenText, briefing.spokenText.contains("calendar is clear"))
    }

    @Test
    fun `a calendar that throws makes the events unknown`() = runTest {
        val throwing = object : io.github.tweeter042.alarmclock.core.model.service.CalendarSource by calendar {
            override suspend fun events(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent> =
                throw IllegalStateException("provider died")
        }
        val briefing = DefaultBriefingComposer(context, settings, weatherProvider, throwing, cache, FakeQuotes(), news, clock) { unlocked }
            .compose(everything, clock.now, "en")
        assertFalse(briefing.eventsAvailable)
        assertTrue(briefing.events.isEmpty())
        assertEquals(weather, briefing.weather)
    }

    @Test
    fun `when the provider fails the events read before the alarm are used`() = runTest {
        composer().compose(everything, clock.now, "en") // reads and caches the events
        calendar.readable = false
        val briefing = composer().compose(everything, clock.now, "en")
        assertTrue(briefing.eventsAvailable)
        assertEquals(4, briefing.events.size)
    }

    @Test
    fun `before the first unlock with nothing prefetched the events are unknown`() = runTest {
        unlocked = false
        val briefing = composer().compose(everything, clock.now, "en")
        assertFalse(briefing.eventsAvailable)
        assertTrue(briefing.events.isEmpty())
        assertEquals("the locked calendar is not asked", 0, calendar.eventQueries)
    }

    @Test
    fun `before the first unlock the prefetched events are used`() = runTest {
        composer().compose(everything, clock.now, "en") // fills the cache while unlocked
        calendar.eventList = emptyList()
        unlocked = false
        val briefing = composer().compose(everything, clock.now, "th")
        assertEquals(4, briefing.events.size)
        assertTrue(briefing.eventsAvailable)
        assertTrue(briefing.spokenText, briefing.spokenText.contains("วันนี้มีนัดหมาย 4 รายการ"))
    }

    @Test
    fun `missing sources are left out instead of failing`() = runTest {
        weatherProvider.snapshot = null
        calendar.permission = false
        news.result = Result.failure(IllegalStateException("boom"))
        settings.state.value = settings.state.value.copy(morning = MorningSettings(quotesEnabled = false, newsFeedUrl = "https://x"))
        val briefing = composer().compose(everything.copy(briefing = BriefingConfig(enabled = true, includeQuote = false)), clock.now, "en")
        assertNull(briefing.weather)
        assertTrue(briefing.events.isEmpty())
        assertFalse(briefing.eventsAvailable)
        assertNull(briefing.quote)
        assertTrue(briefing.headlines.isEmpty())
        assertEquals(1, weatherProvider.refreshCalls)
        assertFalse(briefing.spokenText.contains("degrees"))
        assertTrue(briefing.spokenText.endsWith("Have a great day!"))
    }

    @Test
    fun `weather switched off is neither shown nor spoken`() = runTest {
        settings.state.value = settings.state.value.copy(weather = settings.state.value.weather.copy(enabled = false))
        val briefing = composer().compose(everything, clock.now, "en")
        assertNull(briefing.weather)
        assertFalse(briefing.spokenText.contains("degrees"))
    }
}
