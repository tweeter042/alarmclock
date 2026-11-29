package io.github.tweeter042.alarmclock.feature.connected.ui.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.feature.connected.music.MusicSetup

/** Settings › Integrations › Music apps. */
@Composable
internal fun MusicAppsRoute(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val context = LocalContext.current
    val vm = appViewModel { g -> MusicAppsViewModel(g.music, g.music as? MusicSetup) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.refresh()
        onPauseOrDispose { }
    }
    MusicAppsScreen(
        state = state,
        actions = MusicAppsActions(
            onOpen = { target -> graph.music.launch(context, target) },
            onTestSpotify = vm::testSpotify,
            onStopSpotify = vm::stopSpotify,
        ),
        onBack = onBack,
    )
}
