package io.github.tweeter042.alarmclock.feature.sleep.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.navigation.BedtimeSettingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HealthConnectRoute

/** Sleep stats destination (Health Connect is re-read whenever the screen comes back). */
@Composable
internal fun SleepStatsDestination(navController: NavHostController) {
    val vm = appViewModel { graph -> SleepStatsViewModel(graph.settings, graph.events, graph.health) }
    val state by vm.state.collectAsStateWithLifecycle()
    // The first resume is the initial load; later ones (back from Health Connect) read it again.
    val resumes = remember { intArrayOf(0) }
    LifecycleResumeEffect(vm) {
        if (resumes[0]++ > 0) vm.refresh()
        onPauseOrDispose { }
    }
    SleepStatsScreen(
        state = state,
        actions = StatsActions(
            onBack = { navController.popBackStack() },
            onPeriod = vm::selectPeriod,
            onOpenHealthConnect = { navController.navigate(HealthConnectRoute) { launchSingleTop = true } },
            onOpenBedtime = { navController.navigate(BedtimeSettingsRoute) { launchSingleTop = true } },
        ),
    )
}
