package io.github.tweeter042.alarmclock.feature.clock

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.github.tweeter042.alarmclock.core.ui.navigation.BedsideClockRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.StopwatchRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.TimerRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WorldClockRoute
import io.github.tweeter042.alarmclock.feature.clock.bedside.BedsideClockDestination
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchDestination
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerDestination
import io.github.tweeter042.alarmclock.feature.clock.worldclock.WorldClockDestination

/**
 * Registers every destination owned by :feature:clock (called from the app's NavHost): the World
 * clock, Timer and Stopwatch tabs and the full-screen bedside (night) clock.
 */
fun NavGraphBuilder.clockGraph(navController: NavHostController) {
    composable<WorldClockRoute> { WorldClockDestination(navController) }
    composable<TimerRoute> { TimerDestination(navController) }
    composable<StopwatchRoute> { StopwatchDestination(navController) }
    composable<BedsideClockRoute> { BedsideClockDestination(navController) }
}
