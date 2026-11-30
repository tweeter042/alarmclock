package io.github.tweeter042.alarmclock.feature.alarms

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmGroupsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmsRoute
import io.github.tweeter042.alarmclock.feature.alarms.edit.AlarmEditorRoute
import io.github.tweeter042.alarmclock.feature.alarms.groups.AlarmGroupsRoute as AlarmGroupsDestination
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmListRoute

/**
 * Registers every destination owned by :feature:alarms (called from the app's NavHost):
 * the alarm list (home screen), the alarm editor and the groups screen.
 */
fun NavGraphBuilder.alarmsGraph(navController: NavHostController) {
    composable<AlarmsRoute> { entry -> AlarmListRoute(navController, entry) }
    composable<AlarmEditRoute> { entry -> AlarmEditorRoute(entry.toRoute<AlarmEditRoute>(), navController, entry) }
    composable<AlarmGroupsRoute> { AlarmGroupsDestination(navController) }
}
