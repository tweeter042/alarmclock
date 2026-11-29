package io.github.tweeter042.alarmclock.feature.sleep.sounds

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.SleepSoundLevels
import io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.SleepSoundMixer
import io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.SoundGenerators

/**
 * Streams a procedurally generated sound to an [AudioTrack] (USAGE_MEDIA, 32-bit float, stereo)
 * from its own audio-priority thread. The [SleepSoundMixer] does fades and crossfades sample by
 * sample; the user's volume goes straight to the track so the slider reacts at once even with
 * the large power-saving buffers.
 */
internal class SleepSoundEngine(private val sampleRate: Int = SAMPLE_RATE) {
    private val mixer = SleepSoundMixer(sampleRate) { sound -> SoundGenerators.create(sound, sampleRate) }

    @Volatile
    private var running = false
    private var thread: Thread? = null

    @Volatile
    private var track: AudioTrack? = null

    @Volatile
    private var gain = SleepSoundLevels.gainFor(50)

    /** Level of the fade envelope as last rendered (0 after a finished fade-out). */
    val fadeLevel: Float get() = mixer.fadeLevel

    val isRunning: Boolean get() = running

    /** Starts playing [sound] (fading in from silence). Returns false if no audio output could be opened. */
    fun start(sound: SleepSound, volumePercent: Int, fadeInMillis: Int): Boolean {
        setVolume(volumePercent)
        mixer.setSound(sound, crossfadeMillis = if (running) SleepSoundMixer.DEFAULT_CROSSFADE_MILLIS else 0)
        mixer.setVolume(1f, rampMillis = 0)
        if (!running) mixer.fadeTo(0f, 0)
        mixer.fadeTo(1f, fadeInMillis)
        if (running) return true
        val output = buildTrack() ?: return false
        track = output
        running = true
        thread = Thread({ loop(output) }, "AlarmClock-SleepSounds").apply {
            isDaemon = true
            start()
        }
        return true
    }

    /** Crossfades to [sound]. */
    fun setSound(sound: SleepSound) = mixer.setSound(sound)

    fun setVolume(volumePercent: Int) {
        gain = SleepSoundLevels.gainFor(volumePercent)
        runCatching { track?.setVolume(gain) }
    }

    fun fadeTo(level: Float, millis: Int) = mixer.fadeTo(level, millis)

    fun setDucked(ducked: Boolean) = mixer.setDucked(ducked)

    /** Stops the audio thread and releases the track (blocks briefly). */
    fun stop() {
        running = false
        val worker = thread
        thread = null
        if (worker != null && worker !== Thread.currentThread()) runCatching { worker.join(STOP_JOIN_MILLIS) }
    }

    private fun buildTrack(): AudioTrack? = try {
        val minBytes = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val bufferBytes = maxOf(minBytes, sampleRate * BYTES_PER_FRAME / 4)
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING)
            .setBufferSizeInBytes(bufferBytes)
            .build()
            .takeIf { it.state == AudioTrack.STATE_INITIALIZED }
            ?.also { it.setVolume(gain) }
    } catch (e: RuntimeException) {
        SleepTrace.e("Sleep sound output could not be opened", e)
        null
    }

    private fun loop(output: AudioTrack) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
        val buffer = FloatArray(FRAMES_PER_WRITE * 2)
        try {
            output.play()
            while (running) {
                mixer.render(buffer, FRAMES_PER_WRITE)
                val written = output.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
                if (written < 0) {
                    SleepTrace.w("Sleep sound output failed ($written)")
                    break
                }
            }
        } catch (e: RuntimeException) {
            SleepTrace.e("Sleep sound playback stopped", e)
        } finally {
            running = false
            runCatching { output.pause() }
            runCatching { output.flush() }
            runCatching { output.release() }
            if (track === output) track = null
        }
    }

    companion object {
        const val SAMPLE_RATE = 48_000
        private const val FRAMES_PER_WRITE = 2_048
        private const val BYTES_PER_FRAME = 2 * 4
        private const val STOP_JOIN_MILLIS = 600L
    }
}
