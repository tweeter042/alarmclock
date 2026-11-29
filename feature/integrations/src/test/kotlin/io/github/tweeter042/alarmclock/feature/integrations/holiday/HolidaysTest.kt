package io.github.tweeter042.alarmclock.feature.integrations.holiday

import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.HolidaySettings
import io.github.tweeter042.alarmclock.feature.integrations.common.CalendarPermissionException
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeCalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeClock
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeHolidayRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Names are the enum names here; the real EN/TH names are checked with resources in ResourcesTest. */
internal val testNames = HolidayNames { it.name to "th:${it.name}" }

class ThaiHolidayGeneratorTest {
    private val generator = ThaiHolidayGenerator(testNames)

    private fun dates(year: Int) = generator.forYear(year).map { it.date.toString() }

    @Test
    fun `fixed-date holidays of 2026, 2027 and 2028`() {
        for (year in 2026..2028) {
            assertEquals(
                listOf(
                    "$year-01-01", "$year-04-06", "$year-04-13", "$year-04-14", "$year-04-15", "$year-05-01", "$year-05-04",
                    "$year-06-03", "$year-07-28", "$year-08-12", "$year-10-13", "$year-10-23", "$year-12-05", "$year-12-10", "$year-12-31",
                ),
                dates(year),
            )
        }
    }

    @Test
    fun `every generated holiday is built in, enabled and named in both languages`() {
        val holidays = generator.forYear(2027)
        assertTrue(holidays.all { it.source == HolidaySource.BUILT_IN && it.enabled && it.id == 0L })
        val songkran = holidays.filter { it.date.monthValue == 4 && it.date.dayOfMonth in 13..15 }
        assertEquals(3, songkran.size)
        assertEquals("SONGKRAN_1", songkran.first().nameEn)
        assertEquals("th:FATHERS_DAY", holidays.single { it.date == LocalDate.of(2027, 12, 5) }.nameTh)
        assertEquals("one built-in holiday per date", holidays.size, holidays.map { it.date }.distinct().size)
    }

    @Test
    fun `holidays only appear from the year they were introduced`() {
        val dates2018 = dates(2018)
        assertFalse("Queen Suthida's birthday from 2019", "2018-06-03" in dates2018)
        assertFalse("Coronation Day on 4 May from 2020", "2018-05-04" in dates2018)
        assertTrue("2018-07-28" in dates2018)
        assertTrue("2018-10-13" in dates2018)
        assertTrue("2019-06-03" in dates(2019))
    }

    @Test
    fun `ranges cross years`() {
        val range = generator.between(LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 5)).map { it.date.toString() }
        assertEquals(listOf("2026-12-31", "2027-01-01"), range)
        assertTrue(generator.between(LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 1)).isEmpty())
    }
}

class HolidayMergeTest {
    private val generator = ThaiHolidayGenerator(testNames)
    private val year = LocalDate.of(2026, 1, 1) to LocalDate.of(2026, 12, 31)

    @Test
    fun `built-ins, custom and calendar holidays combine sorted by date`() {
        val stored = listOf(
            Holiday(id = 1, date = LocalDate.of(2026, 3, 3), nameEn = "Makha Bucha", source = HolidaySource.CALENDAR),
            Holiday(id = 2, date = LocalDate.of(2026, 9, 9), nameEn = "My day off", source = HolidaySource.CUSTOM, enabled = false),
        )
        val list = HolidayMerge.list(year.first, year.second, builtInEnabled = true, generator, stored)
        assertEquals(17, list.size)
        assertEquals(LocalDate.of(2026, 3, 3), list[1].date)
        val dates = HolidayMerge.enabledDates(year.first, year.second, true, generator, stored)
        assertTrue(LocalDate.of(2026, 3, 3) in dates)
        assertFalse("disabled custom", LocalDate.of(2026, 9, 9) in dates)
        assertTrue(LocalDate.of(2026, 12, 5) in dates)
    }

    @Test
    fun `an override row switches one built-in holiday off`() {
        val override = Holiday(id = 7, date = LocalDate.of(2026, 5, 4), nameEn = "x", source = HolidaySource.BUILT_IN, enabled = false)
        val list = HolidayMerge.list(year.first, year.second, true, generator, listOf(override))
        val coronation = list.single { it.date == LocalDate.of(2026, 5, 4) }
        assertFalse(coronation.enabled)
        assertEquals(7L, coronation.id)
        assertEquals("CORONATION_DAY", coronation.nameEn)
        assertFalse(LocalDate.of(2026, 5, 4) in HolidayMerge.enabledDates(year.first, year.second, true, generator, listOf(override)))
    }

    @Test
    fun `without the built-in source only stored holidays count`() {
        val custom = Holiday(id = 1, date = LocalDate.of(2026, 1, 2), nameEn = "Bridge day", source = HolidaySource.CUSTOM)
        val list = HolidayMerge.list(year.first, year.second, builtInEnabled = false, generator, listOf(custom))
        assertEquals(listOf(custom), list)
        assertEquals(setOf(LocalDate.of(2026, 1, 2)), HolidayMerge.enabledDates(year.first, year.second, false, generator, listOf(custom)))
    }

    @Test
    fun `switching holidays on and off through the repository`() = runTest {
        val repository = FakeHolidayRepository()
        val builtIn = generator.forYear(2026).single { it.date == LocalDate.of(2026, 4, 6) }
        repository.setHolidayEnabled(builtIn, false)
        repository.setHolidayEnabled(builtIn, false) // idempotent
        assertEquals(1, repository.rows.value.size)
        assertFalse(repository.rows.value.single().enabled)
        repository.setHolidayEnabled(builtIn, true)
        assertTrue("override removed", repository.rows.value.isEmpty())

        val customId = repository.upsert(Holiday(date = LocalDate.of(2026, 2, 2), nameEn = "Mine", source = HolidaySource.CUSTOM))
        repository.setHolidayEnabled(repository.rows.value.single { it.id == customId }, false)
        assertFalse(repository.rows.value.single { it.id == customId }.enabled)
    }

    @Test
    fun `calendars are imported again after a week`() {
        val now = TestTime.NOW_MILLIS
        assertTrue(HolidayMerge.importDue(null, listOf(1L), now))
        assertFalse(HolidayMerge.importDue(now - 6L * 24 * 3_600_000, listOf(1L), now))
        assertTrue(HolidayMerge.importDue(now - 8L * 24 * 3_600_000, listOf(1L), now))
        assertFalse(HolidayMerge.importDue(null, emptyList(), now))
        assertTrue("clock moved back", HolidayMerge.importDue(now + 3_600_000, listOf(1L), now))
    }
}

class HolidayCalendarHeuristicsTest {
    @Test
    fun `google holiday calendars are recognised by their id`() {
        assertTrue(HolidayCalendarHeuristics.looksLikeHolidays("Holidays in Thailand", "me@gmail.com", "en.th#holiday@group.v.calendar.google.com"))
        assertTrue(HolidayCalendarHeuristics.looksLikeHolidays("Anything", "th.th#holiday@group.v.calendar.google.com", null))
    }

    @Test
    fun `names in English and Thai`() {
        assertTrue(HolidayCalendarHeuristics.looksLikeHolidays("Thai holidays", "Samsung", null))
        assertTrue(HolidayCalendarHeuristics.looksLikeHolidays("วันหยุดในประเทศไทย", "me@gmail.com", "me@gmail.com"))
        assertTrue(HolidayCalendarHeuristics.looksLikeHolidays("วันหยุดราชการ", "local", null))
        assertFalse(HolidayCalendarHeuristics.looksLikeHolidays("Work", "me@company.com", "me@company.com"))
        assertFalse(HolidayCalendarHeuristics.looksLikeHolidays("Birthdays", "me@gmail.com", "#contacts@group.v.calendar.google.com"))
        assertFalse(HolidayCalendarHeuristics.looksLikeHolidays("Holiday birthdays", "x", null))
        assertFalse(HolidayCalendarHeuristics.looksLikeHolidays(null, null, null))
    }

    @Test
    fun `thai holiday calendars are told apart`() {
        assertTrue(HolidayCalendarHeuristics.looksThai("Holidays in Thailand", "", null))
        assertTrue(HolidayCalendarHeuristics.looksThai("วันหยุด", "", null))
        assertTrue(HolidayCalendarHeuristics.looksThai("Holidays", "", "en.th#holiday@group.v.calendar.google.com"))
        assertFalse(HolidayCalendarHeuristics.looksThai("Holidays in Japan", "", "en.japanese#holiday@group.v.calendar.google.com"))
    }
}

class CalendarHolidayImportTest {
    private fun utc(date: String) = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun event(title: String, first: String, endExclusive: String, description: String? = null, calendar: Long = 1, allDay: Boolean = true) =
        HolidayEvent(calendar, title, description, utc(first), utc(endExclusive), allDay)

    @Test
    fun `all-day events become calendar holidays on their dates`() {
        val holidays = CalendarHolidayImport.build(
            listOf(
                event("Makha Bucha Day", "2026-03-03", "2026-03-04", "Public holiday"),
                event("Songkran (substitution)", "2026-04-16", "2026-04-18"),
                event("Team offsite", "2026-05-01", "2026-05-02", allDay = false),
            ),
            previous = emptyList(),
        )
        assertEquals(listOf("2026-03-03", "2026-04-16", "2026-04-17"), holidays.map { it.date.toString() })
        assertTrue(holidays.all { it.source == HolidaySource.CALENDAR && it.enabled })
    }

    @Test
    fun `observances are imported switched off and long events ignored`() {
        val holidays = CalendarHolidayImport.build(
            listOf(
                event("Valentine's Day", "2026-02-14", "2026-02-15", "Observance\nTo hide observances, go to Google Calendar Settings"),
                event("School term", "2026-05-10", "2026-06-30"),
            ),
            previous = emptyList(),
        )
        assertEquals(1, holidays.size)
        assertFalse(holidays.single().enabled)
    }

    @Test
    fun `english and thai calendars together give one holiday with both names`() {
        val holidays = CalendarHolidayImport.build(
            listOf(
                event("Visakha Bucha Day", "2026-05-31", "2026-06-01", calendar = 1),
                event("วันวิสาขบูชา", "2026-05-31", "2026-06-01", calendar = 2),
            ),
            previous = emptyList(),
        )
        val holiday = holidays.single()
        assertEquals("Visakha Bucha Day", holiday.nameEn)
        assertEquals("วันวิสาขบูชา", holiday.nameTh)
    }

    @Test
    fun `the user's switches survive a re-import`() {
        val previous = listOf(Holiday(id = 3, date = LocalDate.of(2026, 7, 29), nameEn = "Asanha Bucha Day", source = HolidaySource.CALENDAR, enabled = false))
        val holidays = CalendarHolidayImport.build(listOf(event("Asanha Bucha Day", "2026-07-29", "2026-07-30")), previous)
        assertFalse(holidays.single().enabled)
    }
}

class DefaultHolidayProviderTest {
    private val clock = FakeClock()
    private val repository = FakeHolidayRepository()
    private val settings = FakeSettingsRepository(AppSettings(holidays = HolidaySettings(calendarIds = listOf(5L))))
    private val calendar = FakeCalendarSource()
    private val provider = DefaultHolidayProvider(settings, repository, calendar, ThaiHolidayGenerator(testNames), clock)

    private fun utc(date: String) = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun `import replaces the calendar holidays and records the time`() = runTest {
        calendar.holidayEventList = listOf(
            HolidayEvent(5, "Makha Bucha Day", null, utc("2026-03-03"), utc("2026-03-04"), true),
            HolidayEvent(9, "Other calendar", null, utc("2026-03-05"), utc("2026-03-06"), true),
        )
        repository.upsert(Holiday(date = LocalDate.of(2025, 1, 1), nameEn = "Stale", source = HolidaySource.CALENDAR))
        assertEquals(1, provider.importFromCalendars().getOrThrow())
        assertEquals(listOf("Makha Bucha Day"), repository.rows.value.filter { it.source == HolidaySource.CALENDAR }.map { it.nameEn })
        assertEquals(TestTime.NOW_MILLIS, settings.state.value.holidays.lastCalendarImportAt)
        assertTrue(LocalDate.of(2026, 3, 3) in provider.holidayDates(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun `import needs the calendar permission unless no calendar is chosen`() = runTest {
        calendar.permission = false
        assertTrue(provider.importFromCalendars().exceptionOrNull() is CalendarPermissionException)
        settings.state.value = AppSettings()
        repository.upsert(Holiday(date = LocalDate.of(2026, 3, 3), nameEn = "Old import", source = HolidaySource.CALENDAR))
        assertEquals(0, provider.importFromCalendars().getOrThrow())
        assertTrue(repository.rows.value.isEmpty())
    }

    @Test
    fun `holiday dates honour the built-in switch and disabled rows`() = runTest {
        val from = LocalDate.of(2026, 12, 1)
        val to = LocalDate.of(2026, 12, 31)
        assertEquals(setOf(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 31)), provider.holidayDates(from, to))
        settings.state.value = settings.state.value.copy(holidays = HolidaySettings(builtInThai = false))
        assertTrue(provider.holidayDates(from, to).isEmpty())
        assertEquals(0, provider.holidaysIn(2026).size)
        assertTrue(provider.holidayDates(to, from).isEmpty())
    }
}
