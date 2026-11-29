package io.github.tweeter042.alarmclock.wear.ring

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.wear.WatchLog

/** Repeating alarm vibration on the wrist (VibrationAttributes.USAGE_ALARM: not muted by modes). */
class WatchVibrator(context: Context) {
    private val vibrator: Vibrator? = runCatching { context.getSystemService(VibratorManager::class.java)?.defaultVibrator }.getOrNull()

    @Volatile private var running = false

    fun start(pattern: VibrationPattern) {
        vibrate(VibrationWaveforms.of(pattern))
    }

    /** [pattern] for [durationMillis], then it stops by itself (the test vibration). */
    fun playFor(pattern: VibrationPattern, durationMillis: Long) {
        vibrate(VibrationWaveforms.finite(pattern, durationMillis))
    }

    private fun vibrate(waveform: Waveform) {
        val device = vibrator ?: return
        if (!device.hasVibrator()) return
        val amplitudes = if (device.hasAmplitudeControl()) {
            waveform.amplitudes
        } else {
            waveform.amplitudes.map { if (it == 0) 0 else VibrationEffect.DEFAULT_AMPLITUDE }.toIntArray()
        }
        try {
            val effect = VibrationEffect.createWaveform(waveform.timings, amplitudes, waveform.repeatIndex)
            device.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            running = true
        } catch (t: Throwable) {
            WatchLog.ring.w("Vibration failed", t)
        }
    }

    fun stop() {
        running = false
        runCatching { vibrator?.cancel() }
    }
}

/**
 * The optional ring tone on the watch speaker: the watch's default alarm sound on the alarm stream
 * (USAGE_ALARM), looping; if nothing can be played (no sound set, Direct Boot), beeps from
 * ToneGenerator on the alarm stream.
 */
class WatchTone(private val context: Context) {
    private var player: MediaPlayer? = null
    private var beeper: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var beeping = false

    private val beep = object : Runnable {
        override fun run() {
            if (!beeping) return
            runCatching { beeper?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, BEEP_MILLIS) }
            handler.postDelayed(this, BEEP_PERIOD_MILLIS)
        }
    }

    fun start() {
        if (player != null || beeping) return
        val uri = soundUri()
        if (uri != null && playUri(uri)) return
        startBeeps()
    }

    private fun soundUri(): Uri? = runCatching {
        RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }.getOrNull()

    private fun playUri(uri: Uri): Boolean = try {
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            setDataSource(context, uri)
            isLooping = true
            setOnErrorListener { _, _, _ ->
                WatchLog.ring.w("Ring tone failed while playing; beeping instead")
                releasePlayer()
                startBeeps()
                true
            }
            prepare()
            start()
        }
        true
    } catch (t: Throwable) {
        WatchLog.ring.w("Ring tone could not be played", t)
        releasePlayer()
        false
    }

    private fun startBeeps() {
        if (beeping) return
        beeper = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME) }.getOrNull() ?: return
        beeping = true
        handler.post(beep)
    }

    fun stop() {
        releasePlayer()
        beeping = false
        handler.removeCallbacks(beep)
        runCatching { beeper?.release() }
        beeper = null
    }

    private fun releasePlayer() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    private companion object {
        const val BEEP_MILLIS = 800
        const val BEEP_PERIOD_MILLIS = 1_300L
    }
}
