package io.github.tweeter042.alarmclock.feature.integrations.screenshot

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.entity.CalendarIdentity
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.HolidaySettings
import io.github.tweeter042.alarmclock.core.model.settings.LocationMode
import io.github.tweeter042.alarmclock.core.model.settings.WeatherSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarRulePlanner
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayMerge
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ResourceHolidayNames
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ThaiHolidayGenerator
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceState
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceStatus
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import io.github.tweeter042.alarmclock.feature.integrations.ui.Templates
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarRulesUiState
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarSnapshot
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.RuleEditUiState
import io.github.tweeter042.alarmclock.feature.integrations.ui.holidays.HolidaysUiState
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmsUiState
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationEditUiState
import io.github.tweeter042.alarmclock.feature.integrations.ui.weather.WeatherUiState
import io.github.tweeter042.alarmclock.feature.integrations.weather.HourlyPoint
import java.time.LocalDate

internal const val OUT = "build/screenshots-out"

/** Sample states of every screen, in English or Thai content. */
internal class ScreenshotStates(private val settings: AppSettings) {
    private val thai = settings.region.language == AppLanguage.THAI
    private fun t(en: String, th: String) = if (thai) th else en

    fun weather(): WeatherUiState = WeatherUiState(
        loaded = true,
        settings = settings,
        snapshot = WeatherSnapshot(
            temperatureC = 31.2,
            apparentTemperatureC = 36.4,
            condition = WeatherCondition.PARTLY_CLOUDY,
            weatherCode = 2,
            highC = 33.4,
            lowC = 25.1,
            precipitationChance = 40,
            placeName = t("Pathum Wan", "ปทุมวัน"),
            fetchedAt = TestTime.NOW_MILLIS - 12 * 60_000,
        ),
        hourly = listOf(2, 2, 3, 61, 95, 80).mapIndexed { i, code ->
            HourlyPoint(TestTime.at(2026, 11, 29, 7 + i), code, listOf(10, 15, 30, 60, 80, 55)[i])
        },
    )

    fun weatherManual(): WeatherUiState = weather().copy(
        settings = settings.copy(
            weather = WeatherSettings(locationMode = LocationMode.MANUAL, manualLatitude = 18.79, manualLongitude = 98.98, manualPlaceName = t("Chiang Mai", "เชียงใหม่")),
        ),
        query = t("Chiang", "เชียง"),
        results = listOf(
            PlaceResult(t("Chiang Mai", "เชียงใหม่"), null, t("Thailand", "ประเทศไทย"), 18.79, 98.98),
            PlaceResult(t("Chiang Rai", "เชียงราย"), null, t("Thailand", "ประเทศไทย"), 19.91, 99.84),
            PlaceResult(t("Chiang Khan", "เชียงคาน"), t("Loei", "เลย"), t("Thailand", "ประเทศไทย"), 17.90, 101.67),
        ),
    )

    fun holidays(context: Context): HolidaysUiState {
        val calendarHolidays = listOf(
            Holiday(id = 11, date = LocalDate.of(2026, 3, 3), nameEn = "Makha Bucha Day", nameTh = "วันมาฆบูชา", source = HolidaySource.CALENDAR),
            Holiday(id = 12, date = LocalDate.of(2026, 5, 31), nameEn = "Visakha Bucha Day", nameTh = "วันวิสาขบูชา", source = HolidaySource.CALENDAR),
            Holiday(id = 13, date = LocalDate.of(2026, 6, 1), nameEn = "Substitution day for Visakha Bucha", nameTh = "วันหยุดชดเชยวันวิสาขบูชา", source = HolidaySource.CALENDAR),
            Holiday(id = 14, date = LocalDate.of(2026, 7, 29), nameEn = "Asanha Bucha Day", nameTh = "วันอาสาฬหบูชา", source = HolidaySource.CALENDAR),
            Holiday(id = 15, date = LocalDate.of(2026, 7, 30), nameEn = "Buddhist Lent Day", nameTh = "วันเข้าพรรษา", source = HolidaySource.CALENDAR, enabled = false),
            Holiday(id = 16, date = LocalDate.of(2026, 5, 4), nameEn = "x", source = HolidaySource.BUILT_IN, enabled = false),
            Holiday(id = 17, date = LocalDate.of(2026, 12, 30), nameEn = "Year-end break", nameTh = "หยุดยาวปลายปี", source = HolidaySource.CUSTOM),
        )
        val list = HolidayMerge.list(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            builtInEnabled = true,
            generator = ThaiHolidayGenerator(ResourceHolidayNames(context)),
            stored = calendarHolidays,
        )
        return HolidaysUiState(
            loaded = true,
            year = 2026,
            currentYear = 2026,
            holidays = list,
            settings = settings.copy(holidays = HolidaySettings(calendarIds = listOf(3L), lastCalendarImportAt = TestTime.NOW_MILLIS - 2 * 86_400_000L)),
            calendars = calendars(),
            calendarPermission = true,
        )
    }

    fun calendars(): List<CalendarInfo> = listOf(
        CalendarInfo(3, t("Holidays in Thailand", "วันหยุดในประเทศไทย"), "pim@example.com", 0xFF0B8043.toInt(), looksLikeHolidays = true),
        CalendarInfo(1, t("Work", "งาน"), "pim@company.example", 0xFF3F51B5.toInt(), looksLikeHolidays = false),
        CalendarInfo(2, t("Family", "ครอบครัว"), "pim@example.com", 0xFFE67C73.toInt(), looksLikeHolidays = false),
    )

    private val workRule = CalendarAlarmRule(
        id = 1,
        name = t("Work mornings", "เช้าวันทำงาน"),
        calendarIds = listOf(1L),
        minutesBefore = 60,
        days = IsoDays.WEEKDAYS,
        earliest = AlarmTime(5, 30),
        latest = AlarmTime(10, 30),
        template = Templates.fromAlarm(Alarm(missions = listOf(MissionConfig(MissionType.MATH)))),
    )

    private val flightRule = CalendarAlarmRule(
        id = 2,
        enabled = false,
        name = t("Early flights", "เที่ยวบินเช้า"),
        minutesBefore = 150,
        earliest = AlarmTime(3, 0),
        latest = null,
        keyword = t("Flight", "เที่ยวบิน"),
        ignoreAllDayEvents = true,
    )

    private val events = listOf(
        CalendarEvent(1, 1, t("Team standup", "ประชุมทีมตอนเช้า"), TestTime.at(2026, 11, 30, 8, 30), TestTime.at(2026, 11, 30, 9), false),
        CalendarEvent(2, 1, t("Design review", "รีวิวงานออกแบบ"), TestTime.at(2026, 11, 30, 14), TestTime.at(2026, 11, 30, 15), false),
    )

    fun calendarRules(): CalendarRulesUiState = CalendarRulesUiState(
        loaded = true,
        rules = listOf(workRule, flightRule),
        permission = true,
        calendars = calendars(),
        next = mapOf(1L to CalendarRulePlanner.nextOccurrence(workRule, events, TestTime.NOW_MILLIS, TestTime.ZONE)!!),
    )

    /** The work rule restored on a phone without its work calendar: it asks to have its calendars chosen again. */
    private val restoredWorkRule = workRule.copy(
        calendarIds = emptyList(),
        calendars = listOf(CalendarIdentity(1L, "com.google", "pim@company.example", "pim@company.example", t("Work", "งาน"))),
        calendarState = CalendarChoiceState.CHOOSE_AGAIN,
    )

    fun calendarRulesChooseAgain(): CalendarRulesUiState = calendarRules().copy(
        rules = listOf(restoredWorkRule, flightRule),
        calendars = calendars().filter { it.id != 1L },
        next = mapOf(1L to CalendarRulePlanner.nextOccurrence(restoredWorkRule, events, TestTime.NOW_MILLIS, TestTime.ZONE)!!),
    )

    fun ruleEditChooseAgain(): RuleEditUiState = ruleEdit().copy(
        rule = restoredWorkRule,
        baseline = restoredWorkRule,
        calendars = calendars().filter { it.id != 1L },
    )

    fun holidaysChooseAgain(context: Context): HolidaysUiState = holidays(context).let { state ->
        state.copy(
            settings = state.settings.copy(
                holidays = HolidaySettings(
                    calendars = listOf(CalendarIdentity(3L, "com.google", "pim@example.com", "en.th#holiday@group.v.calendar.google.com", t("Holidays in Thailand", "วันหยุดในประเทศไทย"))),
                    calendarState = CalendarChoiceState.CHOOSE_AGAIN,
                ),
            ),
        )
    }

    fun ruleEdit(): RuleEditUiState = RuleEditUiState(
        loaded = true,
        isNew = false,
        rule = workRule,
        baseline = workRule,
        permission = true,
        calendars = calendars(),
        calendarData = CalendarSnapshot(true, calendars(), events, events),
        alarms = emptyList(),
        defaults = Alarm(),
    )

    private val homeAlarm = LocationAlarm(
        id = 1,
        label = t("Almost home", "ใกล้ถึงบ้านแล้ว"),
        placeName = t("Ari station", "สถานีอารีย์"),
        latitude = 13.7797,
        longitude = 100.5446,
        radiusMeters = 800,
        trigger = GeofenceTrigger.ENTER,
        oneShot = true,
        activeFrom = AlarmTime(17, 0),
        activeTo = AlarmTime(21, 0),
    )

    private val officeAlarm = LocationAlarm(
        id = 2,
        enabled = false,
        label = "",
        placeName = t("Office", "ออฟฟิศ"),
        latitude = 13.7246,
        longitude = 100.5293,
        radiusMeters = 300,
        trigger = GeofenceTrigger.EXIT,
        oneShot = false,
    )

    fun locationAlarms(): LocationAlarmsUiState = LocationAlarmsUiState(
        loaded = true,
        alarms = listOf(homeAlarm, officeAlarm),
        status = GeofenceStatus(GeofenceState.ACTIVE, registered = 1),
    )

    fun locationEdit(): LocationEditUiState = LocationEditUiState(
        loaded = true,
        isNew = false,
        alarm = homeAlarm,
        baseline = homeAlarm,
        placeNameAuto = false,
        cameraVersion = 1,
        defaults = Alarm(),
    )
}
