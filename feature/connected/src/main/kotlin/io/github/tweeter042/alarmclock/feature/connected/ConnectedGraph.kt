package io.github.tweeter042.alarmclock.feature.connected

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.github.tweeter042.alarmclock.core.ui.navigation.HealthConnectRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MusicAppsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SmartThingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WatchRoute
import io.github.tweeter042.alarmclock.feature.connected.ui.health.HealthConnectRoute as HealthConnectScreenRoute
import io.github.tweeter042.alarmclock.feature.connected.ui.music.MusicAppsRoute as MusicAppsScreenRoute
import io.github.tweeter042.alarmclock.feature.connected.ui.smartthings.SmartThingsRoute as SmartThingsScreenRoute
import io.github.tweeter042.alarmclock.feature.connected.ui.watch.WatchRoute as WatchScreenRoute

/** Registers every destination owned by :feature:connected. Called from the app's NavHost. */
fun NavGraphBuilder.connectedGraph(navController: NavHostController) {
    val back: () -> Unit = { navController.popBackStack() }
    composable<SmartThingsRoute> { SmartThingsScreenRoute(onBack = back) }
    composable<WatchRoute> { WatchScreenRoute(onBack = back) }
    composable<HealthConnectRoute> { HealthConnectScreenRoute(onBack = back) }
    composable<MusicAppsRoute> { MusicAppsScreenRoute(onBack = back) }
}
