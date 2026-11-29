package io.github.tweeter042.alarmclock.feature.alarms.vibration

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.feature.alarms.model.PreviewWaveforms

/**
 * Plays a few seconds of a vibration pattern with alarm vibration attributes (USAGE_ALARM), so
 * the preview feels like the real alarm, including in silent mode.
 */
internal class VibrationPreviewer(context: Context) {
    private val vibrator: Vibrator? = runCatching {
        context.applicationContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
    }.getOrNull()
    private val handler = Handler(Looper.getMainLooper())
    private val finished = Runnable { playing = null }

    /** The pattern that is vibrating, or null. */
    var playing: VibrationPattern? by mutableStateOf(null)
        private set

    val available: Boolean get() = vibrator?.hasVibrator() == true

    fun toggle(pattern: VibrationPattern) {
        if (playing == pattern) stop() else play(pattern)
    }

    fun play(pattern: VibrationPattern) {
        val device = vibrator ?: return
        val waveform = PreviewWaveforms.of(pattern)
        try {
            device.cancel()
            device.vibrate(
                VibrationEffect.createWaveform(waveform.timings, waveform.amplitudes, NO_REPEAT),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
            )
            playing = pattern
            handler.removeCallbacks(finished)
            handler.postDelayed(finished, waveform.totalMillis)
        } catch (e: RuntimeException) {
            Log.w("AlarmClock/Alarms", "Vibration preview failed", e)
            playing = null
        }
    }

    fun stop() {
        handler.removeCallbacks(finished)
        if (playing != null) runCatching { vibrator?.cancel() }
        playing = null
    }

    private companion object {
        const val NO_REPEAT = -1
    }
}

/** A [VibrationPreviewer] that stops when the screen stops or leaves the composition. */
@Composable
internal fun rememberVibrationPreviewer(): VibrationPreviewer {
    val context = LocalContext.current
    val previewer = remember(context) { VibrationPreviewer(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(previewer, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) previewer.stop() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            previewer.stop()
        }
    }
    return previewer
}
