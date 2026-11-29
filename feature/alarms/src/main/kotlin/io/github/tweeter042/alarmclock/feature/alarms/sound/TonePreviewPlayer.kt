package io.github.tweeter042.alarmclock.feature.alarms.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import io.github.tweeter042.alarmclock.feature.alarms.model.PreviewVolume
import androidx.core.net.toUri

/**
 * Plays a sound preview the way the alarm will sound: on the alarm stream (USAGE_ALARM, so it is
 * audible in silent mode like the real alarm) at the alarm's volume. With "override system
 * volume" the alarm stream is set to the alarm's volume for the preview and restored afterwards.
 * Only one sound plays at a time; it stops by itself after [MAX_PREVIEW_MILLIS].
 */
internal class TonePreviewPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val audio: AudioManager? = appContext.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stop() }
    private var player: MediaPlayer? = null
    private var savedStreamVolume: Int? = null
    private var focus: AudioFocusRequest? = null

    /** Key of the sound that is playing (tone id or URI), or null. */
    var playingKey: String? by mutableStateOf(null)
        private set

    /** Called on the main thread when a sound cannot be played. */
    var onError: (() -> Unit)? = null

    fun toggle(key: String, uri: Uri, volumePercent: Int, overrideSystemVolume: Boolean) {
        if (playingKey == key) stop() else play(key, uri, volumePercent, overrideSystemVolume)
    }

    fun play(key: String, uri: Uri, volumePercent: Int, overrideSystemVolume: Boolean) {
        stop()
        val mediaPlayer = MediaPlayer()
        try {
            mediaPlayer.setAudioAttributes(ALARM_ATTRIBUTES)
            mediaPlayer.setDataSource(appContext, uri)
            mediaPlayer.isLooping = true
            mediaPlayer.setOnPreparedListener { it.start() }
            mediaPlayer.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "Preview failed ($what/$extra)")
                stop()
                onError?.invoke()
                true
            }
            player = mediaPlayer
            playingKey = key
            applyVolume(mediaPlayer, volumePercent, overrideSystemVolume)
            requestFocus()
            mediaPlayer.prepareAsync()
            handler.postDelayed(autoStop, MAX_PREVIEW_MILLIS)
        } catch (e: Exception) {
            Log.w(TAG, "Preview could not start", e)
            mediaPlayer.release()
            player = null
            playingKey = null
            restoreStream()
            onError?.invoke()
        }
    }

    /** Follows the volume slider while a preview plays. */
    fun updateVolume(volumePercent: Int, overrideSystemVolume: Boolean) {
        val mediaPlayer = player ?: return
        applyVolume(mediaPlayer, volumePercent, overrideSystemVolume)
    }

    fun stop() {
        handler.removeCallbacks(autoStop)
        player?.let { mediaPlayer ->
            runCatching { if (mediaPlayer.isPlaying) mediaPlayer.stop() }
            mediaPlayer.release()
        }
        player = null
        playingKey = null
        restoreStream()
        abandonFocus()
    }

    private fun applyVolume(mediaPlayer: MediaPlayer, volumePercent: Int, overrideSystemVolume: Boolean) {
        val manager = audio
        if (overrideSystemVolume && manager != null) {
            try {
                val max = manager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                val min = runCatching { manager.getStreamMinVolume(AudioManager.STREAM_ALARM) }.getOrDefault(0)
                if (savedStreamVolume == null) savedStreamVolume = manager.getStreamVolume(AudioManager.STREAM_ALARM)
                manager.setStreamVolume(AudioManager.STREAM_ALARM, PreviewVolume.streamIndexFor(volumePercent, min, max), 0)
            } catch (e: SecurityException) {
                Log.w(TAG, "Alarm volume could not be changed for the preview", e)
            }
        } else {
            restoreStream()
        }
        val gain = PreviewVolume.playerGain(volumePercent, overrideSystemVolume)
        runCatching { mediaPlayer.setVolume(gain, gain) }
    }

    private fun restoreStream() {
        val saved = savedStreamVolume ?: return
        savedStreamVolume = null
        runCatching { audio?.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0) }
    }

    private fun requestFocus() {
        val manager = audio ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(ALARM_ATTRIBUTES)
            .build()
        focus = request
        runCatching { manager.requestAudioFocus(request) }
    }

    private fun abandonFocus() {
        val request = focus ?: return
        focus = null
        runCatching { audio?.abandonAudioFocusRequest(request) }
    }

    companion object {
        private const val TAG = "AlarmClock/Alarms"
        const val MAX_PREVIEW_MILLIS = 30_000L
        private val ALARM_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        /** `android.resource://<package>/raw/tone_<id>`: the bundled tone (core:alarm res/raw). */
        fun builtInToneUri(context: Context, toneId: String): Uri =
            "android.resource://${context.packageName}/raw/tone_$toneId".toUri()
    }
}

/** A [TonePreviewPlayer] that stops when the screen stops or leaves the composition. */
@Composable
internal fun rememberTonePreviewPlayer(): TonePreviewPlayer {
    val context = LocalContext.current
    val player = remember(context) { TonePreviewPlayer(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.stop() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.stop()
        }
    }
    return player
}
