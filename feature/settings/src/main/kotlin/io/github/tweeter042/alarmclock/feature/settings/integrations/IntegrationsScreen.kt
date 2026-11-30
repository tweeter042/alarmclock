package io.github.tweeter042.alarmclock.feature.settings.integrations

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsNavRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.CalendarRulesRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HealthConnectRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HolidaysRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.LocationAlarmsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MusicAppsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SmartThingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WatchRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WeatherSettingsRoute
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import kotlin.math.roundToInt

@StringRes
internal fun WeatherCondition.labelRes(): Int = when (this) {
    WeatherCondition.CLEAR -> R.string.settings_weather_clear
    WeatherCondition.PARTLY_CLOUDY -> R.string.settings_weather_partly_cloudy
    WeatherCondition.CLOUDY -> R.string.settings_weather_cloudy
    WeatherCondition.FOG -> R.string.settings_weather_fog
    WeatherCondition.DRIZZLE -> R.string.settings_weather_drizzle
    WeatherCondition.RAIN -> R.string.settings_weather_rain
    WeatherCondition.HEAVY_RAIN -> R.string.settings_weather_heavy_rain
    WeatherCondition.THUNDERSTORM -> R.string.settings_weather_thunderstorm
    WeatherCondition.SNOW -> R.string.settings_weather_snow
    WeatherCondition.UNKNOWN -> R.string.settings_weather_unknown
}

/** A temperature in the user's unit, e.g. "31 °C". */
@Composable
internal fun temperature(celsius: Double, unit: TemperatureUnit, f: UiFormatters): String = when (unit) {
    TemperatureUnit.CELSIUS -> stringResource(R.string.settings_temperature_example_c, f.time.number(celsius.roundToInt()))
    TemperatureUnit.FAHRENHEIT -> stringResource(R.string.settings_temperature_example_f, f.time.number((celsius * 9.0 / 5.0 + 32.0).roundToInt()))
}

/** Settings › Integrations. */
@Composable
internal fun IntegrationsRoute(onBack: () -> Unit, onNavigate: (Any) -> Unit) {
    val vm = appViewModel { g ->
        IntegrationsViewModel(
            settings = g.settings,
            weather = g.weather,
            holidays = g.holidayProvider,
            calendar = g.calendar,
            calendarRules = g.calendarRules,
            locationAlarms = g.locationAlarms,
            smartHome = g.smartHome,
            wear = g.wear,
            health = g.health,
            music = g.music,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { }
    }
    IntegrationsScreen(state, onBack, onNavigate)
}

@Composable
internal fun IntegrationsScreen(state: IntegrationsUiState, onBack: () -> Unit, onNavigate: (Any) -> Unit) {
    SettingsScaffold(
        title = stringResource(R.string.settings_integrations_title),
        onBack = onBack,
        testTag = SettingsTestTags.INTEGRATIONS,
    ) {
        item(key = "info") {
            SettingsGroup(title = stringResource(R.string.settings_integrations_section_info)) {
                SettingsNavRow(stringResource(R.string.settings_integrations_weather), onClick = { onNavigate(WeatherSettingsRoute) }, summary = weatherStatus(state), icon = AppIcons.Sun)
                GroupDivider()
                SettingsNavRow(stringResource(R.string.settings_integrations_holidays), onClick = { onNavigate(HolidaysRoute) }, summary = holidaysStatus(state), icon = AppIcons.Flag)
                GroupDivider()
                SettingsNavRow(stringResource(R.string.settings_integrations_calendar), onClick = { onNavigate(CalendarRulesRoute) }, summary = calendarStatus(state), icon = AppIcons.Event)
                GroupDivider()
                SettingsNavRow(stringResource(R.string.settings_integrations_location), onClick = { onNavigate(LocationAlarmsRoute) }, summary = locationStatus(state), icon = AppIcons.Location)
            }
        }
        item(key = "devices") {
            SettingsGroup(title = stringResource(R.string.settings_integrations_section_devices)) {
                SettingsNavRow(stringResource(R.string.settings_integrations_smartthings), onClick = { onNavigate(SmartThingsRoute) }, summary = smartThingsStatus(state), icon = AppIcons.Lightbulb)
                GroupDivider()
                SettingsNavRow(stringResource(R.string.settings_integrations_watch), onClick = { onNavigate(WatchRoute) }, summary = watchStatus(state), icon = AppIcons.Watch)
                GroupDivider()
                SettingsNavRow(stringResource(R.string.settings_integrations_health), onClick = { onNavigate(HealthConnectRoute) }, summary = healthStatus(state), icon = AppIcons.Health)
                GroupDivider()
                SettingsNavRow(stringResource(R.string.settings_integrations_music), onClick = { onNavigate(MusicAppsRoute) }, summary = musicStatus(state), icon = AppIcons.Music)
            }
        }
    }
}

@Composable
private fun weatherStatus(state: IntegrationsUiState): String {
    val settings = state.settings
    if (!settings.weather.enabled) return stringResource(R.string.settings_off)
    val snapshot = state.weather ?: return stringResource(R.string.settings_integrations_weather_no_data)
    val f = rememberUiFormatters()
    val temp = temperature(snapshot.temperatureC, settings.region.temperatureUnit, f)
    val condition = stringResource(snapshot.condition.labelRes())
    val place = snapshot.placeName ?: settings.weather.manualPlaceName
    return if (place.isNullOrBlank()) {
        stringResource(R.string.settings_integrations_weather_now, temp, condition)
    } else {
        stringResource(R.string.settings_integrations_weather_now_place, temp, condition, place)
    }
}

@Composable
private fun holidaysStatus(state: IntegrationsUiState): String {
    val f = rememberUiFormatters()
    val holidays = state.settings.holidays
    val sources = buildList {
        if (holidays.builtInThai) add(stringResource(R.string.settings_integrations_holidays_thai))
        if (holidays.calendarIds.isNotEmpty()) {
            add(pluralStringResource(R.plurals.settings_integrations_holiday_calendars, holidays.calendarIds.size, f.time.number(holidays.calendarIds.size)))
        }
    }
    if (sources.isEmpty()) return stringResource(R.string.settings_off)
    val count = state.holidaysThisYear
    val joined = sources.joinToString(stringResource(R.string.settings_list_separator))
    return if (count == null) joined else stringResource(R.string.settings_integrations_holidays_count, joined, pluralStringResource(R.plurals.settings_integrations_holidays_year, count, f.time.number(count)))
}

@Composable
private fun calendarStatus(state: IntegrationsUiState): String {
    val f = rememberUiFormatters()
    return when {
        state.calendarRules == 0 -> stringResource(R.string.settings_integrations_calendar_none)
        !state.calendarPermission -> stringResource(R.string.settings_integrations_calendar_permission)
        else -> stringResource(R.string.settings_integrations_on_of, f.time.number(state.calendarRulesOn), f.time.number(state.calendarRules))
    }
}

@Composable
private fun locationStatus(state: IntegrationsUiState): String {
    val f = rememberUiFormatters()
    return if (state.locationAlarms == 0) {
        stringResource(R.string.settings_integrations_location_none)
    } else {
        stringResource(R.string.settings_integrations_on_of, f.time.number(state.locationAlarmsOn), f.time.number(state.locationAlarms))
    }
}

/** The SmartThings connection in a word, as its own screen and the health check see it. */
@Composable
private fun smartThingsStatus(state: IntegrationsUiState): String = stringResource(
    when (state.smartThings) {
        SmartHomeConnection.NOT_SET_UP -> R.string.settings_integrations_not_connected
        SmartHomeConnection.PAUSED -> R.string.settings_integrations_paused
        SmartHomeConnection.CONNECTED -> R.string.settings_integrations_connected
        SmartHomeConnection.SIGN_IN_AGAIN -> R.string.settings_integrations_sign_in_again
    },
)

@Composable
private fun watchStatus(state: IntegrationsUiState): String {
    if (!state.settings.watch.syncEnabled) return stringResource(R.string.settings_integrations_watch_sync_off)
    val watch = state.watches.firstOrNull() ?: return stringResource(R.string.settings_integrations_watch_none)
    return stringResource(if (watch.nearby) R.string.settings_integrations_watch_connected else R.string.settings_integrations_watch_away, watch.displayName)
}

@Composable
private fun healthStatus(state: IntegrationsUiState): String = stringResource(
    when (state.health) {
        null -> R.string.settings_health_checking_short
        HealthAvailability.AVAILABLE -> if (state.healthPermission) R.string.settings_integrations_connected else R.string.settings_integrations_health_permission
        HealthAvailability.NOT_INSTALLED -> R.string.settings_integrations_health_not_installed
        HealthAvailability.UPDATE_REQUIRED -> R.string.settings_integrations_health_update
        HealthAvailability.NOT_SUPPORTED -> R.string.settings_integrations_health_not_supported
    },
)

@Composable
private fun musicStatus(state: IntegrationsUiState): String =
    if (state.musicApps.isEmpty()) {
        stringResource(R.string.settings_integrations_music_none)
    } else {
        state.musicApps.take(3).joinToString(stringResource(R.string.settings_list_separator))
    }
