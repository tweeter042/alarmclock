package io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp

import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A sample-accurate linear ramp (fades, volume changes without zipper noise). */
internal class GainRamp(initial: Float) {
    var value: Float = initial
        private set
    var target: Float = initial
        private set
    private var step = 0f
    private var remaining = 0

    val isRamping: Boolean get() = remaining > 0

    fun rampTo(newTarget: Float, frames: Int) {
        target = newTarget
        if (frames <= 0) {
            value = newTarget
            remaining = 0
            step = 0f
        } else {
            step = (newTarget - value) / frames
            remaining = frames
        }
    }

    fun next(): Float {
        if (remaining > 0) {
            remaining--
            value = if (remaining == 0) target else value + step
        }
        return value
    }
}

/** Loudness curve of the volume slider: perceptually even steps (squared), 0 % is silent. */
object SleepSoundLevels {
    fun gainFor(volumePercent: Int): Float {
        val p = volumePercent.coerceIn(0, 100) / 100f
        return p * p
    }
}

/**
 * Mixes the current sound with the user's volume, fades (in, out, timer end), ducking and
 * equal-power crossfades between sounds. Commands may come from any thread; they are applied at
 * the start of the next [render] call (on the audio thread), so rendering never blocks.
 */
internal class SleepSoundMixer(
    private val sampleRate: Int,
    private val factory: (SleepSound) -> SoundGenerator,
) {
    private sealed interface Command {
        data class Sound(val sound: SleepSound, val crossfadeMillis: Int) : Command
        data class Volume(val gain: Float, val rampMillis: Int) : Command
        data class Fade(val level: Float, val millis: Int) : Command
        data class Duck(val ducked: Boolean) : Command
    }

    private val commands = ConcurrentLinkedQueue<Command>()
    private var current: SoundGenerator? = null
    private var currentSound: SleepSound? = null
    private var next: SoundGenerator? = null
    private var crossfadeFrames = 0
    private var crossfadePosition = 0
    private val volume = GainRamp(0f)
    private val fade = GainRamp(0f)
    private val duck = GainRamp(1f)
    private var scratchNext = FloatArray(0)

    /** Last fade level reached on the audio thread (0 after a completed fade-out). */
    @Volatile
    var fadeLevel: Float = 0f
        private set

    /** True while a fade is still moving. */
    @Volatile
    var fading: Boolean = false
        private set

    fun setSound(sound: SleepSound, crossfadeMillis: Int = DEFAULT_CROSSFADE_MILLIS) {
        commands += Command.Sound(sound, crossfadeMillis)
    }

    fun setVolume(gain: Float, rampMillis: Int = VOLUME_RAMP_MILLIS) {
        commands += Command.Volume(gain.coerceIn(0f, 1f), rampMillis)
    }

    /** Fades the whole output to [level] (0..1) over [millis]. */
    fun fadeTo(level: Float, millis: Int) {
        commands += Command.Fade(level.coerceIn(0f, 1f), millis)
    }

    fun setDucked(ducked: Boolean) {
        commands += Command.Duck(ducked)
    }

    fun render(out: FloatArray, frames: Int) {
        applyCommands()
        val samples = frames * 2
        if (scratchNext.size < samples) scratchNext = FloatArray(samples)
        val generator = current
        if (generator == null) {
            out.fill(0f, 0, samples)
        } else {
            generator.render(out, frames)
            val incoming = next
            if (incoming != null) {
                incoming.render(scratchNext, frames)
                for (f in 0 until frames) {
                    val t = (crossfadePosition + f).toFloat() / crossfadeFrames
                    val inGain = if (t >= 1f) 1f else sin(t * PI / 2).toFloat()
                    val outGain = if (t >= 1f) 0f else cos(t * PI / 2).toFloat()
                    out[2 * f] = out[2 * f] * outGain + scratchNext[2 * f] * inGain
                    out[2 * f + 1] = out[2 * f + 1] * outGain + scratchNext[2 * f + 1] * inGain
                }
                crossfadePosition += frames
                if (crossfadePosition >= crossfadeFrames) {
                    current = incoming
                    next = null
                }
            }
        }
        for (f in 0 until frames) {
            val g = volume.next() * fade.next() * duck.next()
            out[2 * f] = clamp(out[2 * f] * g)
            out[2 * f + 1] = clamp(out[2 * f + 1] * g)
        }
        fadeLevel = fade.value
        fading = fade.isRamping
    }

    private fun applyCommands() {
        while (true) {
            when (val command = commands.poll() ?: return) {
                is Command.Sound -> switchTo(command.sound, command.crossfadeMillis)
                is Command.Volume -> volume.rampTo(command.gain, frames(command.rampMillis))
                is Command.Fade -> fade.rampTo(command.level, frames(command.millis))
                is Command.Duck -> duck.rampTo(if (command.ducked) DUCK_GAIN else 1f, frames(DUCK_RAMP_MILLIS))
            }
        }
    }

    private fun switchTo(sound: SleepSound, crossfadeMillis: Int) {
        if (sound == currentSound && next == null) return
        val generator = factory(sound)
        currentSound = sound
        if (current == null || crossfadeMillis <= 0) {
            current = generator
            next = null
        } else {
            // A switch during a crossfade restarts it from the sound that is fading in.
            if (next != null) current = next
            next = generator
            crossfadeFrames = frames(crossfadeMillis).coerceAtLeast(1)
            crossfadePosition = 0
        }
    }

    private fun frames(millis: Int): Int = (millis.coerceAtLeast(0).toLong() * sampleRate / 1_000L).toInt()

    private fun clamp(x: Float): Float = when {
        x.isNaN() -> 0f
        x > 1f -> 1f
        x < -1f -> -1f
        else -> x
    }

    companion object {
        const val DEFAULT_CROSSFADE_MILLIS = 1_500
        const val VOLUME_RAMP_MILLIS = 250
        const val DUCK_RAMP_MILLIS = 300
        const val DUCK_GAIN = 0.25f
    }
}
