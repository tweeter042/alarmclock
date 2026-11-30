package io.github.tweeter042.alarmclock.feature.integrations.calendar

import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.entity.CalendarIdentity
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.entity.restoredFrom
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.HolidaySettings
import io.github.tweeter042.alarmclock.feature.integrations.holiday.DefaultHolidayProvider
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayEvent
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ThaiHolidayGenerator
import io.github.tweeter042.alarmclock.feature.integrations.holiday.testNames
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeCalendarRuleRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeCalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeClock
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeHolidayRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Calendar ids are numbered by each phone's calendar provider: restored calendar choices are found
 * again by the identities of their calendars (account, owner, name).
 */
class CalendarChoicesTest {

    private fun google(id: Long, name: String, account: String = "me@gmail.com", owner: String = account) =
        CalendarInfo(id, name, account, color = 0, looksLikeHolidays = false, accountType = GOOGLE, ownerAccount = owner)

    private fun local(id: Long, name: String) =
        CalendarInfo(id, name, "My calendar", color = 0, looksLikeHolidays = false, accountType = LOCAL, ownerAccount = "My calendar")

    // The old phone.
    private val work = google(7, "Work", owner = "work-team@group.calendar.google.com")
    private val personal = google(3, "me@gmail.com")
    private val thaiHolidays = google(9, "Holidays in Thailand", owner = THAI_HOLIDAYS)
    private val oldPhone = listOf(personal, work, thaiHolidays, google(2, "Birthdays", owner = "addressbook#contacts@group.v.calendar.google.com"))

    private fun identity(calendar: CalendarInfo) = CalendarChoices.identityOf(calendar)

    // --- finding a calendar again ----------------------------------------------------------------

    @Test
    fun `the same account's calendar is found under the id it has on this phone`() {
        // On the new phone calendar 7 is "Birthdays"; "Work" got id 12.
        val newPhone = listOf(google(7, "Birthdays", owner = "addressbook#contacts@group.v.calendar.google.com"), google(12, "Work", owner = work.ownerAccount), google(4, "me@gmail.com"))
        assertEquals(12L, CalendarChoices.find(identity(work), newPhone)?.id)
        assertEquals(4L, CalendarChoices.find(identity(personal), newPhone)?.id)
    }

    @Test
    fun `a renamed calendar is found by its owner address`() {
        val newPhone = listOf(google(5, "Work (old team)", owner = work.ownerAccount), google(6, "Work"))
        assertEquals(5L, CalendarChoices.find(identity(work), newPhone)?.id)
    }

    @Test
    fun `a calendar of an account that is not on this phone is not found`() {
        val newPhone = listOf(google(1, "Work", account = "someone.else@gmail.com", owner = "someone.else@gmail.com"), local(2, "Work"))
        assertNull(CalendarChoices.find(identity(personal), newPhone))
        // Not even a calendar of the same name in another account.
        assertNull(CalendarChoices.find(identity(work).copy(ownerAccount = ""), newPhone))
    }

    @Test
    fun `a public holiday calendar is found when another account subscribes to it`() {
        val newPhone = listOf(google(21, "วันหยุดในประเทศไทย", account = "new@gmail.com", owner = THAI_HOLIDAYS), google(22, "new@gmail.com", account = "new@gmail.com"))
        assertEquals(21L, CalendarChoices.find(identity(thaiHolidays), newPhone)?.id)
    }

    @Test
    fun `local calendars sharing their owner are told apart by name, and never guessed`() {
        val chosen = local(30, "Gym")
        val newPhone = listOf(local(40, "Family"), local(41, "Gym"))
        assertEquals(41L, CalendarChoices.find(identity(chosen), newPhone)?.id)
        // Renamed among several of the same owner: only the same id on the same phone says which.
        val renamed = listOf(local(29, "Family"), local(30, "Workouts"))
        assertEquals(30L, CalendarChoices.find(identity(chosen), renamed, idsAreThisPhones = true)?.id)
        assertNull("another phone's id says nothing", CalendarChoices.find(identity(chosen), renamed))
        assertNull(CalendarChoices.find(identity(chosen), listOf(local(40, "Family"), local(42, "Workouts")), idsAreThisPhones = true))
        // Resolving a restored choice: by id only when it was restored on its own phone.
        val gym = CalendarAlarmRule(id = 4, calendarIds = listOf(30), calendars = listOf(identity(chosen)))
        assertEquals(listOf(30L), CalendarChoices.resolve(gym.restoredFrom(samePhone = true), renamed).calendarIds)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, CalendarChoices.resolve(gym.restoredFrom(samePhone = false), renamed).calendarState)
    }

    @Test
    fun `a calendar with another owner is not taken for one of the same name`() {
        val newPhone = listOf(google(12, "Work", owner = "other-team@group.calendar.google.com"))
        assertNull(CalendarChoices.find(identity(work), newPhone))
    }

    // --- restored choices ------------------------------------------------------------------------

    private val rule = CalendarAlarmRule(
        id = 1,
        name = "Work meetings",
        calendarIds = listOf(7),
        calendars = listOf(identity(work)),
    )

    @Test
    fun `a rule restored on another phone is found again there`() {
        val restored = rule.restoredFrom(samePhone = false)
        assertEquals(emptyList<Long>(), restored.calendarIds)
        assertEquals(CalendarChoiceState.RESTORED, restored.calendarState)

        val newPhone = listOf(google(7, "Birthdays", owner = "addressbook#contacts@group.v.calendar.google.com"), google(12, "Work (renamed)", owner = work.ownerAccount))
        val found = CalendarChoices.resolve(restored, newPhone)
        assertEquals(listOf(12L), found.calendarIds)
        assertEquals(CalendarChoiceState.OK, found.calendarState)
        assertEquals(listOf(CalendarIdentity(12, GOOGLE, "me@gmail.com", work.ownerAccount, "Work (renamed)")), found.calendars)
        // Found once, it stays as it is.
        assertSame(found, CalendarChoices.resolve(found, newPhone))
    }

    @Test
    fun `a restored rule whose calendar is missing matches every calendar until it is chosen again`() {
        val restored = rule.copy(calendarIds = listOf(7, 3), calendars = listOf(identity(work), identity(personal))).restoredFrom(samePhone = false)
        val newPhone = listOf(google(4, "me@gmail.com"))
        val missing = CalendarChoices.resolve(restored, newPhone)
        assertEquals(emptyList<Long>(), missing.calendarIds)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, missing.calendarState)
        assertEquals("kept for a later try", restored.calendars, missing.calendars)
        assertEquals(CalendarChoices.ChooseAgain.NOT_FOUND, CalendarChoices.chooseAgain(missing.calendarChoice, newPhone, readable = true))

        // The work account syncs later: found then.
        val synced = newPhone + google(15, "Work", owner = work.ownerAccount)
        val found = CalendarChoices.resolve(missing, synced)
        assertEquals(listOf(4L, 15L), found.calendarIds)
        assertEquals(CalendarChoiceState.OK, found.calendarState)
        assertNull(CalendarChoices.chooseAgain(found.calendarChoice, synced, readable = true))
    }

    @Test
    fun `on the same phone a restored rule keeps its ids while it is checked`() {
        val restored = rule.restoredFrom(samePhone = true)
        assertEquals(listOf(7L), restored.calendarIds)
        assertEquals(CalendarChoiceState.RESTORED, restored.calendarState)
        assertEquals(listOf(7L), CalendarChoices.resolve(restored, oldPhone).calendarIds)
        assertEquals(CalendarChoiceState.OK, CalendarChoices.resolve(restored, oldPhone).calendarState)
    }

    @Test
    fun `a rule saved without identities keeps its ids only on its own phone`() {
        val legacy = CalendarAlarmRule(id = 2, calendarIds = listOf(7))
        assertEquals(legacy, legacy.restoredFrom(samePhone = true))
        val elsewhere = legacy.restoredFrom(samePhone = false)
        assertEquals(emptyList<Long>(), elsewhere.calendarIds)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, elsewhere.calendarState)
        // Nothing to look for: it stays to be chosen again.
        assertSame(elsewhere, CalendarChoices.resolve(elsewhere, oldPhone))
        // Every calendar stays every calendar.
        val all = CalendarAlarmRule(id = 3)
        assertEquals(all, all.restoredFrom(samePhone = false))
    }

    @Test
    fun `restoring twice changes nothing more`() {
        listOf(true, false).forEach { samePhone ->
            val once = rule.restoredFrom(samePhone)
            assertEquals(once, once.restoredFrom(samePhone))
            val legacy = CalendarAlarmRule(calendarIds = listOf(7)).restoredFrom(samePhone)
            assertEquals(legacy, legacy.restoredFrom(samePhone))
        }
    }

    @Test
    fun `a choice of this phone gets identities only when asked to record them`() {
        val legacy = CalendarAlarmRule(id = 2, calendarIds = listOf(3, 7, 99))
        assertSame(legacy, CalendarChoices.resolve(legacy, oldPhone))
        val recorded = CalendarChoices.resolve(legacy, oldPhone, backfill = true)
        assertEquals(listOf(3L, 7L, 99L), recorded.calendarIds)
        assertEquals(listOf(identity(personal), identity(work)), recorded.calendars)
        assertEquals(CalendarChoiceState.OK, recorded.calendarState)
    }

    @Test
    fun `a choice none of whose calendars is on this phone any more asks to be chosen again`() {
        val gone = CalendarAlarmRule(calendarIds = listOf(50))
        assertEquals(CalendarChoices.ChooseAgain.GONE, CalendarChoices.chooseAgain(gone.calendarChoice, oldPhone, readable = true))
        // Unknown without calendar access (or when nothing could be read).
        assertNull(CalendarChoices.chooseAgain(gone.calendarChoice, emptyList(), readable = true))
        assertNull(CalendarChoices.chooseAgain(gone.calendarChoice, oldPhone, readable = false))
        assertNull(CalendarChoices.chooseAgain(CalendarAlarmRule(calendarIds = listOf(50, 7)).calendarChoice, oldPhone, readable = true))
    }

    @Test
    fun `restored choices, and those to be chosen again that may still turn up, are waiting`() {
        assertTrue(CalendarChoices.waiting(rule.restoredFrom(samePhone = false).calendarChoice))
        assertTrue(CalendarChoices.waiting(rule.restoredFrom(samePhone = true).calendarChoice))
        assertTrue(CalendarChoices.waiting(CalendarChoices.resolve(rule.restoredFrom(samePhone = false), emptyList()).calendarChoice))
        assertFalse("nothing to look for", CalendarChoices.waiting(CalendarAlarmRule(calendarIds = listOf(7)).restoredFrom(samePhone = false).calendarChoice))
        assertFalse(CalendarChoices.waiting(rule.calendarChoice))
        assertFalse(CalendarChoices.waiting(HolidaySettings().calendarChoice))
    }

    @Test
    fun `names come from this phone, else from the identities`() {
        assertEquals(listOf("Work"), CalendarChoices.names(rule.calendarChoice, emptyList()))
        assertEquals(listOf("Work", "Holidays in Thailand"), CalendarChoices.names(CalendarAlarmRule(calendarIds = listOf(7, 9)).calendarChoice, oldPhone))
        assertEquals(listOf("Work"), CalendarChoices.names(rule.restoredFrom(samePhone = false).calendarChoice, emptyList()))
        assertEquals(emptyList<String>(), CalendarChoices.names(CalendarAlarmRule(calendarIds = listOf(50)).calendarChoice, oldPhone))
    }

    @Test
    fun `what the user ticks is kept with the identities of those calendars`() {
        val chosen = CalendarChoices.chosen(setOf(9L, 7L), oldPhone)
        assertEquals(listOf(7L, 9L), chosen.ids)
        assertEquals(listOf(identity(work), identity(thaiHolidays)), chosen.identities)
        assertEquals(CalendarChoiceState.OK, chosen.state)
        assertEquals(CalendarChoice(emptyList(), emptyList(), CalendarChoiceState.OK), CalendarChoices.chosen(emptySet(), oldPhone))
    }

    // --- holiday calendars -----------------------------------------------------------------------

    private val holidayChoice = HolidaySettings(calendarIds = listOf(9), calendars = listOf(identity(thaiHolidays)), lastCalendarImportAt = 5L)

    @Test
    fun `holiday calendars restored on another phone are found again or wait to be chosen`() {
        val restored = holidayChoice.restoredFrom(samePhone = false)
        assertEquals(emptyList<Long>(), restored.calendarIds)
        assertEquals(CalendarChoiceState.RESTORED, restored.calendarState)
        val newPhone = listOf(google(33, "Holidays in Thailand", account = "new@gmail.com", owner = THAI_HOLIDAYS))
        assertEquals(listOf(33L), CalendarChoices.resolve(restored, newPhone).calendarIds)
        val nowhere = CalendarChoices.resolve(restored, listOf(google(1, "new@gmail.com", account = "new@gmail.com")))
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, nowhere.calendarState)
        assertEquals("no other calendar's events become holidays", emptyList<Long>(), nowhere.calendarIds)
        // Without identities from another phone: chosen again.
        val legacy = HolidaySettings(calendarIds = listOf(9)).restoredFrom(samePhone = false)
        assertEquals(emptyList<Long>(), legacy.calendarIds)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, legacy.calendarState)
        assertEquals(HolidaySettings(calendarIds = listOf(9)), HolidaySettings(calendarIds = listOf(9)).restoredFrom(samePhone = true))
    }

    // --- the keeper --------------------------------------------------------------------------------

    @Test
    fun `the keeper finds restored choices once the calendar can be read`() = runTest {
        val settings = FakeSettingsRepository(AppSettings(holidays = holidayChoice.restoredFrom(samePhone = false)))
        // Rule 2 was chosen on this phone (after the restore), before identities were kept.
        val rules = FakeCalendarRuleRepository(listOf(rule.restoredFrom(samePhone = false), CalendarAlarmRule(id = 2, calendarIds = listOf(4))))
        val calendar = FakeCalendarSource(permission = false)
        val keeper = CalendarChoiceKeeper(settings, rules, calendar)

        // No calendar access yet: nothing changes (the rule matches every calendar meanwhile).
        assertFalse(keeper.update(backfill = true))
        assertEquals(CalendarChoiceState.RESTORED, rules.rows.value.first().calendarState)
        // Access, but nothing synced yet: still waiting, not "not found".
        calendar.permission = true
        assertFalse(keeper.update())
        assertEquals(CalendarChoiceState.RESTORED, settings.state.value.holidays.calendarState)

        calendar.calendarList = listOf(google(12, "Work", owner = work.ownerAccount), google(4, "me@gmail.com"), google(33, "Holidays in Thailand", owner = THAI_HOLIDAYS))
        assertTrue(keeper.update(backfill = true))
        assertEquals(listOf(12L), rules.rows.value.first().calendarIds)
        assertEquals(CalendarChoiceState.OK, rules.rows.value.first().calendarState)
        assertEquals(listOf(33L), settings.state.value.holidays.calendarIds)
        assertEquals(CalendarChoiceState.OK, settings.state.value.holidays.calendarState)
        assertEquals("the import time is the import's", 5L, settings.state.value.holidays.lastCalendarImportAt)
        // The rule saved before identities were kept gets them (this phone's ids).
        assertEquals(listOf(identity(google(4, "me@gmail.com"))), rules.rows.value[1].calendars)
        assertEquals(listOf(4L), rules.rows.value[1].calendarIds)
    }

    @Test
    fun `the keeper records identities for this phone's choices only when told`() = runTest {
        val rules = FakeCalendarRuleRepository(listOf(CalendarAlarmRule(id = 2, calendarIds = listOf(3))))
        val settings = FakeSettingsRepository(AppSettings(holidays = HolidaySettings(calendarIds = listOf(9))))
        val keeper = CalendarChoiceKeeper(settings, rules, FakeCalendarSource(calendarList = oldPhone))
        assertTrue(keeper.update())
        assertTrue(rules.rows.value.single().calendars.isEmpty())
        assertTrue(keeper.update(backfill = true))
        assertEquals(listOf(identity(personal)), rules.rows.value.single().calendars)
        assertEquals(listOf(identity(thaiHolidays)), settings.state.value.holidays.calendars)
    }

    @Test
    fun `a rule deleted while it is found again is not brought back`() = runTest {
        val rules = object : io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository by FakeCalendarRuleRepository(listOf(rule.restoredFrom(samePhone = false))) {
            override suspend fun get(id: Long): CalendarAlarmRule? = null
            override suspend fun upsert(rule: CalendarAlarmRule): Long = throw AssertionError("deleted rules stay deleted")
        }
        rules.resolveCalendarChoices(listOf(google(12, "Work", owner = work.ownerAccount)))
    }

    // --- the holiday import waits ------------------------------------------------------------------

    private fun utc(date: String) = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun `the holiday import waits for restored holiday calendars and keeps the restored holidays`() = runTest {
        val repository = FakeHolidayRepository(listOf(Holiday(date = LocalDate.of(2026, 3, 3), nameEn = "Makha Bucha Day", source = HolidaySource.CALENDAR)))
        val settings = FakeSettingsRepository(AppSettings(holidays = holidayChoice.restoredFrom(samePhone = false)))
        val calendar = FakeCalendarSource(permission = false)
        val keeper = CalendarChoiceKeeper(settings, null, calendar)
        val provider = DefaultHolidayProvider(settings, repository, calendar, ThaiHolidayGenerator(testNames), FakeClock()) { keeper.updateHolidays() }

        // Not found yet (no calendar access): nothing is imported, the restored holidays stay.
        assertEquals(0, provider.importFromCalendars().getOrThrow())
        assertEquals(listOf("Makha Bucha Day"), repository.rows.value.map { it.nameEn })
        assertEquals("not counted as imported", 5L, settings.state.value.holidays.lastCalendarImportAt)

        // Found on this phone (id 33): imported from there.
        calendar.permission = true
        calendar.calendarList = listOf(google(33, "Holidays in Thailand", owner = THAI_HOLIDAYS), google(9, "Birthdays", owner = "addressbook#contacts@group.v.calendar.google.com"))
        calendar.holidayEventList = listOf(
            HolidayEvent(33, "Visakha Bucha Day", null, utc("2026-05-31"), utc("2026-06-01"), true),
            HolidayEvent(9, "Mum's birthday", null, utc("2026-06-02"), utc("2026-06-03"), true),
        )
        assertEquals(1, provider.importFromCalendars().getOrThrow())
        assertEquals(listOf("Visakha Bucha Day"), repository.rows.value.filter { it.source == HolidaySource.CALENDAR }.map { it.nameEn })
    }

    @Test
    fun `holiday calendars to be chosen again import nothing and remove nothing`() = runTest {
        val repository = FakeHolidayRepository(listOf(Holiday(date = LocalDate.of(2026, 3, 3), nameEn = "Makha Bucha Day", source = HolidaySource.CALENDAR)))
        val settings = FakeSettingsRepository(AppSettings(holidays = HolidaySettings(calendarIds = listOf(9)).restoredFrom(samePhone = false)))
        val provider = DefaultHolidayProvider(settings, repository, FakeCalendarSource(calendarList = oldPhone), ThaiHolidayGenerator(testNames), FakeClock())
        assertEquals(0, provider.importFromCalendars().getOrThrow())
        assertEquals(1, repository.rows.value.size)
    }

    private companion object {
        const val GOOGLE = "com.google"
        const val LOCAL = "LOCAL"
        const val THAI_HOLIDAYS = "en.th#holiday@group.v.calendar.google.com"
    }
}
