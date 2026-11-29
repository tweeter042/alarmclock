package io.github.tweeter042.alarmclock.feature.integrations

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.CalendarRuleEditRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.CalendarRulesRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HolidaysRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.LocationAlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.LocationAlarmsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WeatherSettingsRoute
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarRuleEditRoute as CalendarRuleEditDestination
import io.github.tweeter042.alarmclock.feature.integrations.ui.calendar.CalendarRulesRoute as CalendarRulesDestination
import io.github.tweeter042.alarmclock.feature.integrations.ui.holidays.HolidaysRoute as HolidaysDestination
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmEditRoute as LocationAlarmEditDestination
import io.github.tweeter042.alarmclock.feature.integrations.ui.location.LocationAlarmsRoute as LocationAlarmsDestination
import io.github.tweeter042.alarmclock.feature.integrations.ui.weather.WeatherSettingsRoute as WeatherSettingsDestination

/**
 * Registers every destination owned by :feature:integrations (called from the app's NavHost):
 * weather settings, holidays, calendar alarms (list + editor) and location alarms (list + editor).
 */
fun NavGraphBuilder.integrationsGraph(navController: NavHostController) {
    composable<WeatherSettingsRoute> { WeatherSettingsDestination(navController) }
    composable<HolidaysRoute> { HolidaysDestination(navController) }
    composable<CalendarRulesRoute> { CalendarRulesDestination(navController) }
    composable<CalendarRuleEditRoute> { entry -> CalendarRuleEditDestination(entry.toRoute<CalendarRuleEditRoute>(), navController) }
    composable<LocationAlarmsRoute> { LocationAlarmsDestination(navController) }
    composable<LocationAlarmEditRoute> { entry -> LocationAlarmEditDestination(entry.toRoute<LocationAlarmEditRoute>(), navController) }
}
