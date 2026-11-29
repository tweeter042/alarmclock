package io.github.tweeter042.alarmclock.feature.settings.defaults

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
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
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import kotlin.math.roundToInt

private const val TAG = "AlarmClock/Settings"

/** Pure volume arithmetic of the sound preview (the same rules the ring engine follows). */
object PreviewVolume {
    /** Alarm-stream index for [volumePercent] of [maxIndex], never below max(1, [minIndex]). */
    fun streamIndexFor(volumePercent: Int, minIndex: Int, maxIndex: Int): Int {
        if (maxIndex <= 0) return 0
        val floor = maxOf(1, minIndex).coerceAtMost(maxIndex)
        return (volumePercent.coerceIn(0, 100) / 100f * maxIndex).roundToInt().coerceIn(floor, maxIndex)
    }
}

/**
 * Plays a bundled tone the way an alarm sounds: on the alarm stream (audible in silent mode) at
 * the chosen volume. The alarm volume is set for the preview and restored afterwards. One tone
 * at a time; it stops by itself after [MAX_PREVIEW_MILLIS].
 */
internal class TonePreview(context: Context) {
    private val app = context.applicationContext ?: context
    private val audio: AudioManager? = app.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stop() }
    private var player: MediaPlayer? = null
    private var savedVolume: Int? = null
    private var focus: AudioFocusRequest? = null

    /** The tone that is playing, or null. */
    var playing: String? by mutableStateOf(null)
        private set

    fun toggle(toneId: String, volumePercent: Int) {
        if (playing == toneId) stop() else play(toneId, volumePercent)
    }

    fun play(toneId: String, volumePercent: Int) {
        stop()
        val media = MediaPlayer()
        try {
            media.setAudioAttributes(ATTRIBUTES)
            media.setDataSource(app, "android.resource://${app.packageName}/raw/tone_$toneId".toUri())
            media.isLooping = true
            media.setOnPreparedListener { it.start() }
            media.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "Tone preview failed ($what/$extra)")
                stop()
                true
            }
            player = media
            playing = toneId
            setVolume(volumePercent)
            requestFocus()
            media.prepareAsync()
            handler.postDelayed(autoStop, MAX_PREVIEW_MILLIS)
        } catch (e: Exception) {
            Log.w(TAG, "Tone preview could not start (${e.javaClass.simpleName})")
            media.release()
            player = null
            playing = null
            restoreVolume()
        }
    }

    /** Follows the volume slider while a tone plays. */
    fun updateVolume(volumePercent: Int) {
        if (player != null) setVolume(volumePercent)
    }

    fun stop() {
        handler.removeCallbacks(autoStop)
        player?.let { media ->
            runCatching { if (media.isPlaying) media.stop() }
            media.release()
        }
        player = null
        playing = null
        restoreVolume()
        focus?.let { request -> runCatching { audio?.abandonAudioFocusRequest(request) } }
        focus = null
    }

    private fun setVolume(volumePercent: Int) {
        val manager = audio ?: return
        try {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val min = runCatching { manager.getStreamMinVolume(AudioManager.STREAM_ALARM) }.getOrDefault(0)
            if (savedVolume == null) savedVolume = manager.getStreamVolume(AudioManager.STREAM_ALARM)
            manager.setStreamVolume(AudioManager.STREAM_ALARM, PreviewVolume.streamIndexFor(volumePercent, min, max), 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "Alarm volume could not be set for the preview")
        }
    }

    private fun restoreVolume() {
        val saved = savedVolume ?: return
        savedVolume = null
        runCatching { audio?.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0) }
    }

    private fun requestFocus() {
        val manager = audio ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(ATTRIBUTES).build()
        focus = request
        runCatching { manager.requestAudioFocus(request) }
    }

    companion object {
        const val MAX_PREVIEW_MILLIS = 20_000L
        private val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }
}

/** A short, non-repeating rendition of a vibration pattern (ms per segment, amplitude 0..255). */
class PreviewWaveform(val timings: LongArray, val amplitudes: IntArray) {
    val totalMillis: Long get() = timings.sum()
}

/** Preview waveforms that follow the ring engine's patterns for about three seconds. Pure. */
object PreviewWaveforms {
    const val PREVIEW_MILLIS = 3_200L
    private const val MAX = 255

    fun of(pattern: VibrationPattern): PreviewWaveform {
        val cycle = cycleOf(pattern)
        val timings = ArrayList<Long>()
        val amplitudes = ArrayList<Int>()
        var total = 0L
        while (total < PREVIEW_MILLIS) {
            cycle.forEach { (ms, amplitude) ->
                timings += ms
                amplitudes += amplitude
                total += ms
            }
        }
        while (amplitudes.isNotEmpty() && amplitudes.last() == 0) {
            timings.removeAt(timings.lastIndex)
            amplitudes.removeAt(amplitudes.lastIndex)
        }
        return PreviewWaveform(timings.toLongArray(), amplitudes.toIntArray())
    }

    private fun cycleOf(pattern: VibrationPattern): List<Pair<Long, Int>> = when (pattern) {
        VibrationPattern.BASIC -> listOf(800L to MAX, 800L to 0)
        VibrationPattern.HEARTBEAT -> listOf(120L to MAX, 120L to 0, 180L to 170, 900L to 0)
        VibrationPattern.RAPID -> listOf(150L to MAX, 150L to 0)
        VibrationPattern.WAVE -> {
            val steps = listOf(40, 80, 120, 160, 200, 230, 255)
            steps.map { 110L to it } + steps.reversed().map { 110L to it } + listOf(500L to 0)
        }
        VibrationPattern.SOS -> {
            fun letter(on: Long, pause: Long) = listOf(on to MAX, 200L to 0, on to MAX, 200L to 0, on to MAX, pause to 0)
            letter(200L, 600L) + letter(600L, 600L) + letter(200L, 1_400L)
        }
        VibrationPattern.TICK_TOCK -> listOf(60L to MAX, 940L to 0, 60L to 140, 940L to 0)
        VibrationPattern.ESCALATING -> listOf(500L to 64, 700L to 0, 500L to 128, 700L to 0, 500L to 192, 700L to 0, 700L to MAX, 500L to 0)
    }
}

/** Plays a few seconds of a vibration pattern with alarm vibration attributes. */
internal class VibrationPreview(context: Context) {
    private val vibrator: Vibrator? = runCatching {
        context.applicationContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
    }.getOrNull()
    private val handler = Handler(Looper.getMainLooper())
    private val finished = Runnable { playing = null }

    var playing: VibrationPattern? by mutableStateOf(null)
        private set

    val available: Boolean get() = vibrator?.hasVibrator() == true

    fun toggle(pattern: VibrationPattern) {
        if (playing == pattern) stop() else play(pattern)
    }

    private fun play(pattern: VibrationPattern) {
        val device = vibrator ?: return
        val waveform = PreviewWaveforms.of(pattern)
        try {
            device.cancel()
            device.vibrate(
                VibrationEffect.createWaveform(waveform.timings, waveform.amplitudes, -1),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
            )
            playing = pattern
            handler.removeCallbacks(finished)
            handler.postDelayed(finished, waveform.totalMillis)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Vibration preview failed (${e.javaClass.simpleName})")
            playing = null
        }
    }

    fun stop() {
        handler.removeCallbacks(finished)
        if (playing != null) runCatching { vibrator?.cancel() }
        playing = null
    }
}

/** Previews that stop when the screen stops or leaves the composition. */
@Composable
internal fun rememberPreviews(): Pair<TonePreview, VibrationPreview> {
    val context = LocalContext.current
    val tone = remember(context) { TonePreview(context) }
    val vibration = remember(context) { VibrationPreview(context) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(tone, vibration, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                tone.stop()
                vibration.stop()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            tone.stop()
            vibration.stop()
        }
    }
    return tone to vibration
}
