package io.github.tweeter042.alarmclock.feature.sleep.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.TopLevelActions
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.BedtimeSettingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HealthConnectRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SleepSoundsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SleepStatsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WakeCalculatorRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WatchRoute
import io.github.tweeter042.alarmclock.feature.sleep.sounds.BoundSleepSoundPlayer

/** The Sleep tab destination. */
@Composable
internal fun SleepDestination(navController: NavHostController) {
    val context = LocalContext.current.applicationContext
    val vm = appViewModel { graph ->
        SleepViewModel(graph.settings, graph.engine, graph.alarms, graph.health, graph.wear, BoundSleepSoundPlayer(context))
    }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.refreshLastNight()
        onPauseOrDispose { }
    }
    fun open(route: Any) = navController.navigate(route) { launchSingleTop = true }
    SleepScreen(
        state = state,
        actions = SleepActions(
            onOpenSounds = { open(SleepSoundsRoute) },
            onOpenCalculator = { open(WakeCalculatorRoute) },
            onOpenBedtime = { open(BedtimeSettingsRoute) },
            onOpenStats = { open(SleepStatsRoute) },
            onConnectHealth = { open(HealthConnectRoute) },
            onEditAlarm = { id -> if (id > 0) open(AlarmEditRoute(alarmId = id)) },
            onOpenWatch = { open(WatchRoute) },
            onStopSound = vm::stopSound,
        ),
        topActions = { TopLevelActions(navController) },
    )
}
