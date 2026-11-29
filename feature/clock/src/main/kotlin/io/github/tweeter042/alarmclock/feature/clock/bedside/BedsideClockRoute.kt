package io.github.tweeter042.alarmclock.feature.clock.bedside

import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import kotlinx.coroutines.delay

/** The bedside / night clock destination: ViewModel, auto-hiding controls and the window effects. */
@Composable
internal fun BedsideClockDestination(navController: NavHostController) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val vm = appViewModel { graph -> BedsideViewModel(graph.engine, graph.weather, DeviceBedsidePreferences(context)) }
    val state by vm.state.collectAsStateWithLifecycle()
    var controlsVisible by rememberSaveable { mutableStateOf(false) }
    var interactions by remember { mutableIntStateOf(0) }
    val screenReader = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }

    NightWindow(brightness = state.prefs.brightness)

    // Controls hide themselves after a few quiet seconds (not for screen-reader users).
    LaunchedEffect(controlsVisible, interactions) {
        if (controlsVisible && !screenReader) {
            delay(CONTROLS_TIMEOUT_MILLIS)
            controlsVisible = false
        }
    }

    BedsideClockScreen(
        state = state,
        controlsVisible = controlsVisible,
        actions = BedsideActions(
            onToggleControls = { controlsVisible = !controlsVisible },
            onBrightnessChange = {
                interactions++
                vm.setBrightness(it)
            },
            onRedTintChange = {
                interactions++
                vm.setRedTint(it)
            },
            // Opened straight from a shortcut with nothing below it: leave the app instead.
            onExit = { if (!navController.popBackStack()) activity?.finish() },
        ),
    )
}

/**
 * While the night clock is shown: system bars hidden (a swipe shows them briefly), the screen
 * kept on, and the window dimmed to [brightness]. Everything is restored when it is left.
 */
@Composable
private fun NightWindow(brightness: Float) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, view) {
        val controller = WindowCompat.getInsetsController(window, view)
        val behavior = controller.systemBarsBehavior
        val originalBrightness = window.attributes.screenBrightness
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = behavior
            view.keepScreenOn = false
            window.attributes = window.attributes.apply { screenBrightness = originalBrightness }
        }
    }
    LaunchedEffect(window, brightness) {
        window.attributes = window.attributes.apply { screenBrightness = BedsideMath.clampBrightness(brightness) }
    }
}

private const val CONTROLS_TIMEOUT_MILLIS = 6_000L
