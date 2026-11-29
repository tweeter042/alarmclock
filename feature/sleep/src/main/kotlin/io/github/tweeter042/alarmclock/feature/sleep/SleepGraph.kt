package io.github.tweeter042.alarmclock.feature.sleep

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.github.tweeter042.alarmclock.core.ui.navigation.BedtimeSettingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SleepRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SleepSoundsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SleepStatsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WakeCalculatorRoute
import io.github.tweeter042.alarmclock.feature.sleep.calculator.WakeCalculatorDestination
import io.github.tweeter042.alarmclock.feature.sleep.home.SleepDestination
import io.github.tweeter042.alarmclock.feature.sleep.settings.BedtimeSettingsDestination
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SleepSoundsDestination
import io.github.tweeter042.alarmclock.feature.sleep.stats.SleepStatsDestination

/**
 * Registers every destination owned by :feature:sleep (called from the app's NavHost): the Sleep
 * tab, sleep sounds, sleep stats, the bedtime settings and the wake-up calculator.
 */
fun NavGraphBuilder.sleepGraph(navController: NavHostController) {
    composable<SleepRoute> { SleepDestination(navController) }
    composable<SleepSoundsRoute> { SleepSoundsDestination(navController) }
    composable<SleepStatsRoute> { SleepStatsDestination(navController) }
    composable<BedtimeSettingsRoute> { BedtimeSettingsDestination(navController) }
    composable<WakeCalculatorRoute> { WakeCalculatorDestination(navController) }
}
