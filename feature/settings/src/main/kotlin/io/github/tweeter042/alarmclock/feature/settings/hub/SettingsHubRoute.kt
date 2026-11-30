package io.github.tweeter042.alarmclock.feature.settings.hub

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.navigation.AboutRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AccessibilityRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmDefaultsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AppearanceRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.BackupRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.BedtimeSettingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HandwritingModelsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.IntegrationsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.LanguageRegionRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MorningRoutineSettingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.ReliabilityRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SamsungSetupRoute

/** The navigation route of a hub row. */
internal fun HubDestination.route(): Any = when (this) {
    HubDestination.APPEARANCE -> AppearanceRoute
    HubDestination.LANGUAGE_REGION -> LanguageRegionRoute
    HubDestination.ALARM_DEFAULTS -> AlarmDefaultsRoute
    HubDestination.RELIABILITY -> ReliabilityRoute
    HubDestination.SAMSUNG_SETUP -> SamsungSetupRoute
    HubDestination.HANDWRITING -> HandwritingModelsRoute
    HubDestination.INTEGRATIONS -> IntegrationsRoute
    HubDestination.SLEEP -> BedtimeSettingsRoute
    HubDestination.MORNING_ROUTINE -> MorningRoutineSettingsRoute
    HubDestination.BACKUP -> BackupRoute
    HubDestination.ACCESSIBILITY -> AccessibilityRoute
    HubDestination.ABOUT -> AboutRoute
}

/** Settings (opened from the gear of every top-level screen). */
@Composable
internal fun SettingsHubRoute(onBack: () -> Unit, onNavigate: (Any) -> Unit) {
    val graph = LocalAppGraph.current
    val vm = appViewModel { g -> SettingsHubViewModel(g.settings, g.reliability, g.routine) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { }
    }
    SettingsHubScreen(
        state = state,
        versionName = graph.buildInfo.versionName,
        onBack = onBack,
        onOpen = { destination -> onNavigate(destination.route()) },
    )
}
