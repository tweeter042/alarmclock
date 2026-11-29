package io.github.tweeter042.alarmclock.feature.ringing

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.ui.AlarmClockRingRoot
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.ringing.sunrise.SunriseRoute
import io.github.tweeter042.alarmclock.feature.ringing.sunrise.SunriseViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The sunrise before an alarm: shown over the lock screen (it turns the screen on in a dark
 * room), Direct Boot aware. The window brightness rises smoothly from 1 % to the alarm's
 * maximum by the alarm time while the sky brightens; the screen stays on and closes itself when
 * the alarm rings, at the alarm time, or on "Stop sunrise" (the engine stops that sunrise and its
 * light ramp; the alarm still rings).
 */
class SunriseActivity : ComponentActivity() {

    private val graph: AppGraph by lazy { appGraph() }
    private val viewModel: SunriseViewModel by viewModels {
        SunriseViewModel.factory(graph, intent.alarmId(), intent.occurrenceAt())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setBrightness(viewModel.state.value.brightness(System.currentTimeMillis()))

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            // The sky, not the theme, decides the system bar icons (SunriseScreen).
            AlarmClockRingRoot(graph, state.appearance, themedSystemBars = false) {
                SunriseRoute(state, onStop = viewModel::stop)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                viewModel.state.collect { if (it.finished) finish() }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    setBrightness(viewModel.state.value.brightness(System.currentTimeMillis()))
                    delay(BRIGHTNESS_STEP_MILLIS)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.retarget(intent.alarmId(), intent.occurrenceAt())
    }

    private fun setBrightness(value: Float) {
        val attributes = window.attributes
        if (abs(attributes.screenBrightness - value) < 0.002f) return
        attributes.screenBrightness = value.coerceIn(0.01f, 1f)
        window.attributes = attributes
    }

    private companion object {
        /** Brightness steps are tiny (≈ 0.1 % a second over 15 minutes), so the ramp looks continuous. */
        const val BRIGHTNESS_STEP_MILLIS = 500L

        fun Intent?.alarmId(): Long = this?.getLongExtra(RingScreens.EXTRA_ALARM_ID, -1L) ?: -1L

        fun Intent?.occurrenceAt(): Long = this?.getLongExtra(RingScreens.EXTRA_OCCURRENCE_AT, -1L) ?: -1L
    }
}
