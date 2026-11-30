package io.github.tweeter042.alarmclock.feature.integrations.ui

import androidx.lifecycle.SavedStateHandle
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.entity.CalendarIdentity
import io.github.tweeter042.alarmclock.core.model.entity.restoredFrom
import io.github.tweeter042.alarmclock.core.model.settings.HolidaySettings
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.LocationMode
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.integrations.calendar.DayPlan
import io.github.tweeter042.alarmclock.feature.integrations.common.OfflineException
import io.github.tweeter042.alarmclock.feature.integrations.holiday.DefaultHolidayProvider
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ThaiHolidayGenerator
import io.github.tweeter042.alarmclock.feature.integrations.holiday.testNames
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceState
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceStatus
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeCalendarRuleRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeCalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeClock
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeHolidayRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeLocationAlarmRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeLocator
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeNamer
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeWeatherProvider
import io.github.tweeter042.alarmclock.feature.integrations.testing.MainDispatcherRule
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarRuleEditViewModel
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarRulesViewModel
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.RuleEditEvent
import io.github.tweeter042.alarmclock.feature.integrations.ui.holidays.HolidaysViewModel
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmEditViewModel
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmsViewModel
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationEditEvent
import io.github.tweeter042.alarmclock.feature.integrations.ui.weather.WeatherSettingsViewModel
import io.github.tweeter042.alarmclock.feature.integrations.weather.Coordinates
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

private val snapshot = WeatherSnapshot(
    temperatureC = 31.0,
    condition = WeatherCondition.CLEAR,
    weatherCode = 0,
    placeName = "Bangkok",
    fetchedAt = TestTime.NOW_MILLIS,
)

class WeatherSettingsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val settings = FakeSettingsRepository(AppSettings())
    private val weather = FakeWeatherProvider(snapshot = snapshot)
    private val clock = FakeClock()

    private fun vm() = WeatherSettingsViewModel(settings, weather, clock)

    @Test
    fun `a recent snapshot is shown without refreshing`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        assertEquals(snapshot, vm.state.value.snapshot)
        assertEquals(0, weather.refreshCalls)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(1, weather.refreshCalls)
    }

    @Test
    fun `search is debounced and choosing a place switches to manual mode`() = runTest(main.dispatcher) {
        weather.places = Result.success(listOf(PlaceResult("Chiang Mai", null, "Thailand", 18.79, 98.98)))
        val vm = vm()
        advanceUntilIdle()
        vm.onQueryChange("Chi")
        vm.onQueryChange("Chiang")
        advanceTimeBy(300)
        assertTrue(weather.searches.isEmpty())
        advanceTimeBy(200)
        advanceUntilIdle()
        assertEquals(listOf("Chiang" to "en"), weather.searches)
        assertEquals("Chiang Mai", vm.state.value.results?.single()?.name)

        vm.choosePlace(vm.state.value.results!!.single())
        advanceUntilIdle()
        val w = settings.state.value.weather
        assertEquals(LocationMode.MANUAL, w.locationMode)
        assertEquals(18.79, w.manualLatitude!!, 0.0)
        assertEquals("Chiang Mai", w.manualPlaceName)
        assertEquals("", vm.state.value.query)
        assertEquals("refreshed for the new place", 1, weather.refreshCalls)
    }

    @Test
    fun `unit, switch and refresh errors`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.setUnit(TemperatureUnit.FAHRENHEIT)
        vm.setEnabled(false)
        advanceUntilIdle()
        assertEquals(TemperatureUnit.FAHRENHEIT, settings.state.value.region.temperatureUnit)
        assertFalse(settings.state.value.weather.enabled)
        weather.refreshResult = { Result.failure(OfflineException()) }
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.state.value.error is OfflineException)
        assertFalse(vm.state.value.refreshing)
    }

    @Test
    fun `an old snapshot refreshes when the screen opens`() = runTest(main.dispatcher) {
        clock.advanceMinutes(45)
        vm()
        advanceUntilIdle()
        assertEquals(1, weather.refreshCalls)
    }
}

class HolidaysViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val settings = FakeSettingsRepository(AppSettings())
    private val repository = FakeHolidayRepository()
    private val calendar = FakeCalendarSource(
        calendarList = listOf(
            CalendarInfo(1, "Work", "me@example.com", 0, looksLikeHolidays = false),
            CalendarInfo(2, "Holidays in Japan", "x", 0, looksLikeHolidays = true),
            CalendarInfo(3, "Holidays in Thailand", "x", 0, looksLikeHolidays = true),
        ),
    )
    private val clock = FakeClock()
    private val provider = DefaultHolidayProvider(settings, repository, calendar, ThaiHolidayGenerator(testNames), clock)

    private fun vm() = HolidaysViewModel(settings, repository, provider, calendar, clock)

    @Test
    fun `this year's holidays with holiday calendars listed first`() = runTest {
        val vm = vm()
        val state = vm.state.value
        assertEquals(2026, state.year)
        assertEquals(15, state.holidays.size)
        assertEquals(listOf(3L, 2L, 1L), state.calendars.map { it.id })
        vm.nextYear()
        assertEquals(2027, vm.state.value.year)
        assertEquals(2027, vm.state.value.holidays.first().date.year)
    }

    @Test
    fun `switching a built-in holiday off stores an override`() = runTest {
        val vm = vm()
        val chakri = vm.state.value.holidays.single { it.date == LocalDate.of(2026, 4, 6) }
        vm.setEnabled(chakri, false)
        assertFalse(vm.state.value.holidays.single { it.date == LocalDate.of(2026, 4, 6) }.enabled)
        assertEquals(HolidaySource.BUILT_IN, repository.rows.value.single().source)
        vm.setEnabled(vm.state.value.holidays.single { it.date == LocalDate.of(2026, 4, 6) }, true)
        assertTrue(repository.rows.value.isEmpty())
    }

    @Test
    fun `custom holidays are named in the UI language first`() = runTest {
        settings.state.value = AppSettings(region = RegionSettings(language = AppLanguage.THAI))
        val vm = vm()
        vm.saveCustom(null, LocalDate.of(2026, 12, 30), "หยุดยาว", "")
        val saved = repository.rows.value.single()
        assertEquals("หยุดยาว", saved.nameTh)
        assertEquals("หยุดยาว", saved.nameEn)
        assertEquals(HolidaySource.CUSTOM, saved.source)
        vm.saveCustom(saved, LocalDate.of(2026, 12, 29), "หยุดยาว", "Long weekend")
        assertEquals("Long weekend", repository.rows.value.single().nameEn)
        vm.deleteCustom(repository.rows.value.single())
        assertTrue(repository.rows.value.isEmpty())
    }

    @Test
    fun `choosing calendars imports them`() = runTest {
        val vm = vm()
        vm.chooseCalendars(setOf(3L))
        assertEquals(listOf(3L), settings.state.value.holidays.calendarIds)
        assertEquals(TestTime.NOW_MILLIS, settings.state.value.holidays.lastCalendarImportAt)
        assertFalse(vm.state.value.importing)
        assertEquals(listOf("Holidays in Thailand"), vm.state.value.chosenCalendarNames)
        // Kept with what finds them again after a restore on another phone.
        assertEquals(listOf(CalendarIdentity(3, accountName = "x", displayName = "Holidays in Thailand")), settings.state.value.holidays.calendars)
        assertEquals(CalendarChoiceState.OK, settings.state.value.holidays.calendarState)
    }

    @Test
    fun `restored holiday calendars are found again when the screen can read the calendars`() = runTest {
        val restored = HolidaySettings(calendarIds = listOf(9), calendars = listOf(CalendarIdentity(9, accountName = "x", displayName = "Holidays in Thailand")))
            .restoredFrom(samePhone = false)
        settings.state.value = AppSettings(holidays = restored)
        calendar.permission = false
        val vm = vm()
        assertEquals("the names they had", listOf("Holidays in Thailand"), vm.state.value.chosenCalendarNames)
        assertFalse(vm.state.value.chooseCalendarsAgain)

        calendar.permission = true
        vm.refreshCalendars()
        assertEquals(listOf(3L), settings.state.value.holidays.calendarIds)
        assertEquals(CalendarChoiceState.OK, settings.state.value.holidays.calendarState)

        // Not on this phone: to be chosen again.
        settings.state.value = AppSettings(holidays = restored.copy(calendars = listOf(CalendarIdentity(9, accountName = "x", displayName = "Holidays in Laos"))))
        vm.refreshCalendars()
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, settings.state.value.holidays.calendarState)
        assertTrue(vm.state.value.chooseCalendarsAgain)
        vm.chooseCalendars(setOf(3L))
        assertFalse(vm.state.value.chooseCalendarsAgain)
    }

    @Test
    fun `the holidays screen finds restored calendar alarm rules too`() = runTest {
        val rules = FakeCalendarRuleRepository(
            listOf(CalendarAlarmRule(id = 1, calendarIds = listOf(9), calendars = listOf(CalendarIdentity(9, accountName = "me@example.com", displayName = "Work"))).restoredFrom(samePhone = false)),
        )
        HolidaysViewModel(settings, repository, provider, calendar, clock, rules)
        assertEquals(listOf(1L), rules.rows.value.single().calendarIds)
        assertEquals(CalendarChoiceState.OK, rules.rows.value.single().calendarState)
    }
}

class CalendarRulesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val clock = FakeClock()
    private val meeting = CalendarEvent(1, 1, "Meeting", TestTime.at(2026, 11, 30, 9), TestTime.at(2026, 11, 30, 10), false)
    private val calendar = FakeCalendarSource(eventList = listOf(meeting))
    private val rules = FakeCalendarRuleRepository(listOf(CalendarAlarmRule(id = 1, name = "Work")))

    @Test
    fun `next alarm per rule and toggling`() = runTest {
        val vm = CalendarRulesViewModel(rules, calendar, clock)
        assertEquals(TestTime.at(2026, 11, 30, 8), vm.state.value.next[1L]?.alarmAt)
        vm.setEnabled(rules.rows.value.single(), false)
        assertFalse(rules.rows.value.single().enabled)
        assertNull(vm.state.value.next[1L])
    }

    @Test
    fun `editor previews today and tomorrow and saves`() = runTest {
        val defaults = Alarm(label = "defaults")
        val settings = FakeSettingsRepository(AppSettings(alarmDefaults = defaults))
        val alarms = FakeAlarmRepository(listOf(Alarm(id = 5, label = "Gym", missions = listOf(MissionConfig(MissionType.MATH)))))
        val vm = CalendarRuleEditViewModel(0L, SavedStateHandle(), rules, alarms, settings, calendar, clock)
        val state = vm.state.value
        assertTrue(state.isNew)
        assertTrue(state.usesDefaults)
        assertFalse(state.dirty)
        val (today, tomorrow) = state.preview(clock.now, clock)
        assertTrue(today is DayPlan.NoEvents)
        assertEquals(TestTime.at(2026, 11, 30, 8), (tomorrow as DayPlan.Alarm).alarmAt)

        vm.update { it.copy(name = " Early meetings ", minutesBefore = 90) }
        vm.copyTemplateFrom(alarms.rows.value.single())
        assertTrue(vm.state.value.dirty)
        assertFalse(vm.state.value.usesDefaults)
        assertEquals("", vm.state.value.rule.template.label)
        assertEquals(1, vm.state.value.rule.template.missions.size)
        assertEquals(TestTime.at(2026, 11, 30, 7, 30), (vm.state.value.preview(clock.now, clock).second as DayPlan.Alarm).alarmAt)

        val event = async { vm.events.first() }
        vm.save()
        assertEquals(RuleEditEvent.Saved, event.await())
        val saved = rules.rows.value.last()
        assertEquals("Early meetings", saved.name)
        assertEquals(90, saved.minutesBefore)
    }

    @Test
    fun `restored rules are found again on this phone's calendars`() = runTest {
        calendar.calendarList = listOf(CalendarInfo(12, "Work", "me@gmail.com", 0, looksLikeHolidays = false, accountType = "com.google", ownerAccount = "team@group.calendar.google.com"))
        val identity = CalendarIdentity(7, "com.google", "me@gmail.com", "team@group.calendar.google.com", "Work")
        rules.rows.value = listOf(
            CalendarAlarmRule(id = 1, name = "Work", calendarIds = listOf(7), calendars = listOf(identity)).restoredFrom(samePhone = false),
            CalendarAlarmRule(id = 2, name = "Gym", calendarIds = listOf(30)).restoredFrom(samePhone = false),
        )
        val vm = CalendarRulesViewModel(rules, calendar, clock)
        assertEquals(listOf(12L), rules.rows.value.first().calendarIds)
        assertEquals(CalendarChoiceState.OK, rules.rows.value.first().calendarState)
        // Saved without identities: it matches every calendar and asks to be chosen again.
        assertEquals(emptyList<Long>(), rules.rows.value[1].calendarIds)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, vm.state.value.rules[1].calendarState)

        // The editor: a confirmed choice is kept with its identities and asks no more.
        val editor = CalendarRuleEditViewModel(2L, SavedStateHandle(), rules, FakeAlarmRepository(), FakeSettingsRepository(), calendar, clock)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, editor.state.value.rule.calendarState)
        editor.chooseCalendars(setOf(12L))
        assertEquals(listOf(12L), editor.state.value.rule.calendarIds)
        assertEquals(listOf(identity.copy(id = 12)), editor.state.value.rule.calendars)
        assertEquals(CalendarChoiceState.OK, editor.state.value.rule.calendarState)
        // "All calendars" confirmed is a choice too.
        editor.chooseCalendars(emptySet())
        assertEquals(CalendarChoiceState.OK, editor.state.value.rule.calendarState)
        assertEquals(emptyList<Long>(), editor.state.value.rule.calendarIds)
    }

    @Test
    fun `the calendar alarms screen finds restored holiday calendars too`() = runTest {
        calendar.calendarList = listOf(CalendarInfo(33, "Holidays in Thailand", "me@gmail.com", 0, looksLikeHolidays = true, accountType = "com.google", ownerAccount = "en.th#holiday@group.v.calendar.google.com"))
        val identity = CalendarIdentity(9, "com.google", "me@gmail.com", "en.th#holiday@group.v.calendar.google.com", "Holidays in Thailand")
        val settings = FakeSettingsRepository(AppSettings(holidays = HolidaySettings(calendarIds = listOf(9), calendars = listOf(identity)).restoredFrom(samePhone = false)))
        CalendarRulesViewModel(rules, calendar, clock, settings)
        assertEquals(listOf(33L), settings.state.value.holidays.calendarIds)
        assertEquals(CalendarChoiceState.OK, settings.state.value.holidays.calendarState)
    }

    @Test
    fun `the editor shows a restored rule as found once it can read the calendars, without a change to discard`() = runTest {
        val identity = CalendarIdentity(7, "com.google", "me@gmail.com", "team@group.calendar.google.com", "Work")
        rules.rows.value = listOf(CalendarAlarmRule(id = 1, name = "Work", calendarIds = listOf(7), calendars = listOf(identity)).restoredFrom(samePhone = false))
        calendar.calendarList = listOf(CalendarInfo(12, "Work", "me@gmail.com", 0, looksLikeHolidays = false, accountType = "com.google", ownerAccount = "team@group.calendar.google.com"))
        val editor = CalendarRuleEditViewModel(1L, SavedStateHandle(), rules, FakeAlarmRepository(), FakeSettingsRepository(), calendar, clock)
        assertEquals(listOf(12L), editor.state.value.rule.calendarIds)
        assertFalse(editor.state.value.dirty)
    }

    @Test
    fun `the draft survives process death`() = runTest {
        val handle = SavedStateHandle()
        val settings = FakeSettingsRepository()
        val first = CalendarRuleEditViewModel(1L, handle, rules, FakeAlarmRepository(), settings, calendar, clock)
        first.update { it.copy(latest = AlarmTime(9, 0)) }
        val restored = CalendarRuleEditViewModel(1L, handle, rules, FakeAlarmRepository(), settings, calendar, clock)
        assertEquals(AlarmTime(9, 0), restored.state.value.rule.latest)
        assertTrue(restored.state.value.dirty)
        assertFalse(restored.state.value.isNew)
    }
}

class LocationViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repository = FakeLocationAlarmRepository()
    private val settings = FakeSettingsRepository()
    private val weather = FakeWeatherProvider(places = Result.success(listOf(PlaceResult("Siam", "Bangkok", "Thailand", 13.7456, 100.5341))))
    private val locator = FakeLocator(current = Coordinates(13.80, 100.55), last = Coordinates(13.70, 100.50))
    private val namer = FakeNamer("Chatuchak")

    private fun editor(id: Long = 0L, handle: SavedStateHandle = SavedStateHandle()) =
        LocationAlarmEditViewModel(id, handle, repository, FakeAlarmRepository(), settings, weather, locator, namer, searchDebounceMillis = 100)

    @Test
    fun `a new alarm starts at the last known position`() = runTest(main.dispatcher) {
        val vm = editor()
        advanceUntilIdle()
        assertEquals(13.70, vm.state.value.alarm.latitude, 0.0)
        assertTrue(vm.state.value.isNew)
        assertEquals(1, vm.state.value.cameraVersion)
    }

    @Test
    fun `search, current location and map taps move the place`() = runTest(main.dispatcher) {
        val vm = editor()
        advanceUntilIdle()
        vm.onQueryChange("Siam")
        advanceUntilIdle()
        vm.choosePlace(vm.state.value.results!!.single())
        assertEquals("Siam", vm.state.value.alarm.placeName)
        assertEquals(2, vm.state.value.cameraVersion)

        vm.moveTo(13.71, 100.52)
        advanceUntilIdle()
        assertEquals("tap renames an automatic name", "Chatuchak", vm.state.value.alarm.placeName)
        assertEquals("no camera jump on taps", 2, vm.state.value.cameraVersion)

        vm.setPlaceName("Home")
        vm.useCurrentLocation()
        advanceUntilIdle()
        assertEquals(13.80, vm.state.value.alarm.latitude, 0.0)
        assertEquals("typed names stay", "Home", vm.state.value.alarm.placeName)
        assertEquals(3, vm.state.value.cameraVersion)
    }

    @Test
    fun `no fix reports a failure`() = runTest(main.dispatcher) {
        locator.permission = false
        val vm = editor()
        advanceUntilIdle()
        vm.useCurrentLocation()
        advanceUntilIdle()
        assertTrue(vm.state.value.locateFailed)
        assertFalse(vm.state.value.locating)
    }

    @Test
    fun `saving clamps the radius and trims names`() = runTest(main.dispatcher) {
        val vm = editor()
        advanceUntilIdle()
        vm.update { it.copy(label = "  Wake up  ", trigger = GeofenceTrigger.EXIT) }
        vm.setRadius(12_000)
        assertEquals(5_000, vm.state.value.alarm.radiusMeters)
        val event = async { vm.events.first() }
        vm.save()
        advanceUntilIdle()
        assertEquals(LocationEditEvent.Saved, event.await())
        val saved = repository.rows.value.single()
        assertEquals("Wake up", saved.label)
        assertEquals(GeofenceTrigger.EXIT, saved.trigger)
    }

    @Test
    fun `list toggles and resync`() = runTest(main.dispatcher) {
        repository.rows.value = listOf(LocationAlarm(id = 1, latitude = 1.0, longitude = 1.0))
        var syncs = 0
        val status = MutableStateFlow(GeofenceStatus(GeofenceState.ACTIVE, registered = 1))
        val vm = LocationAlarmsViewModel(repository, status) { syncs++ }
        advanceUntilIdle()
        assertEquals(1, vm.state.value.alarms.size)
        assertEquals(GeofenceState.ACTIVE, vm.state.value.status.state)
        vm.setEnabled(vm.state.value.alarms.single(), false)
        vm.resync("test")
        advanceUntilIdle()
        assertFalse(repository.rows.value.single().enabled)
        assertEquals(1, syncs)
    }
}
