package io.github.tweeter042.alarmclock.feature.sleep.sounds

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.ui.appViewModel

/** Sleep sounds destination. */
@Composable
internal fun SleepSoundsDestination(navController: NavHostController) {
    val context = LocalContext.current.applicationContext
    val vm = appViewModel { graph -> SleepSoundsViewModel(graph.settings, BoundSleepSoundPlayer(context)) }
    val state by vm.state.collectAsStateWithLifecycle()
    SleepSoundsScreen(
        state = state,
        actions = SoundsActions(
            onBack = { navController.popBackStack() },
            onSelect = vm::selectSound,
            onPreviewVolume = vm::previewVolume,
            onCommitVolume = vm::commitVolume,
            onTimer = vm::setTimer,
            onFade = vm::setFadeOut,
            onPlay = vm::play,
            onPause = vm::pause,
            onResume = vm::resume,
            onStop = vm::stop,
        ),
    )
}
