package io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp

import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Endless procedural audio. */
interface SoundGenerator {
    /** Writes [frames] stereo frames (left, right interleaved) to [out]; every sample is finite and within -1..1. */
    fun render(out: FloatArray, frames: Int)
}

/** Creates the generator of each [SleepSound]. Every sound is synthesised on the fly: no audio files. */
object SoundGenerators {
    fun create(sound: SleepSound, sampleRate: Int, seed: Long = System.nanoTime()): SoundGenerator = when (sound) {
        SleepSound.WHITE_NOISE -> WhiteNoise(sampleRate, seed)
        SleepSound.PINK_NOISE -> PinkNoise(sampleRate, seed)
        SleepSound.BROWN_NOISE -> BrownNoise(sampleRate, seed)
        SleepSound.RAIN -> Rain(sampleRate, seed)
        SleepSound.OCEAN -> Ocean(sampleRate, seed)
        SleepSound.FAN -> Fan(sampleRate, seed)
        SleepSound.FIREPLACE -> Fireplace(sampleRate, seed)
        SleepSound.FOREST_NIGHT -> ForestNight(sampleRate, seed)
    }
}

/** Base class: subclasses compute one stereo frame into [left]/[right]; output is soft-clipped. */
internal abstract class StereoGenerator(protected val sampleRate: Int, seed: Long) : SoundGenerator {
    protected val rng = NoiseRandom(seed)
    protected var left = 0f
    protected var right = 0f

    protected abstract fun frame()

    final override fun render(out: FloatArray, frames: Int) {
        var i = 0
        repeat(frames) {
            frame()
            out[i++] = softClip(left)
            out[i++] = softClip(right)
        }
    }
}

/** Flat spectrum, independent channels. */
internal class WhiteNoise(sampleRate: Int, seed: Long) : StereoGenerator(sampleRate, seed) {
    override fun frame() {
        left = rng.bipolar() * LEVEL
        right = rng.bipolar() * LEVEL
    }

    private companion object {
        const val LEVEL = 0.26f
    }
}

/** -3 dB per octave: softer and more balanced than white noise. */
internal class PinkNoise(sampleRate: Int, seed: Long) : StereoGenerator(sampleRate, seed) {
    private val l = PinkFilter()
    private val r = PinkFilter()

    override fun frame() {
        left = l.process(rng.bipolar()) * LEVEL
        right = r.process(rng.bipolar()) * LEVEL
    }

    private companion object {
        const val LEVEL = 1.25f
    }
}

/** -6 dB per octave: a deep, waterfall-like rumble. */
internal class BrownNoise(sampleRate: Int, seed: Long) : StereoGenerator(sampleRate, seed) {
    private val l = BrownFilter()
    private val r = BrownFilter()

    override fun frame() {
        left = l.process(rng.bipolar()) * LEVEL
        right = r.process(rng.bipolar()) * LEVEL
    }

    private companion object {
        const val LEVEL = 1.1f
    }
}

/**
 * Steady rain: a band-limited pink-noise hiss that swells with slow gusts, a distant low rumble
 * and randomized droplet transients (short decaying pings at random pitch, level and position).
 */
internal class Rain(sampleRate: Int, seed: Long) : StereoGenerator(sampleRate, seed) {
    private val pinkL = PinkFilter()
    private val pinkR = PinkFilter()
    private val highL = OnePoleHighPass(450f, sampleRate)
    private val highR = OnePoleHighPass(450f, sampleRate)
    private val lowL = OnePoleLowPass(7_500f, sampleRate)
    private val lowR = OnePoleLowPass(7_500f, sampleRate)
    private val rumbleL = BrownFilter()
    private val rumbleR = BrownFilter()
    private val gust = Wander(rng, 0.72f, 1.0f, 3f, 9f, sampleRate)
    private val drops = Array(MAX_DROPS) { Drop() }
    private var untilNextDrop = 0f

    private class Drop {
        var active = false
        var phase = 0.0
        var step = 0.0
        var amplitude = 0f
        var decay = 0f
        var panLeft = 0f
        var panRight = 0f
        var click = 0
    }

    override fun frame() {
        val g = gust.next()
        var l = lowL.process(highL.process(pinkL.process(rng.bipolar()))) * BED * g
        var r = lowR.process(highR.process(pinkR.process(rng.bipolar()))) * BED * g
        l += rumbleL.process(rng.bipolar()) * RUMBLE
        r += rumbleR.process(rng.bipolar()) * RUMBLE

        untilNextDrop -= 1f
        if (untilNextDrop <= 0f) {
            spawn(g)
            untilNextDrop = rng.exponential(sampleRate / (DROPS_PER_SECOND * g))
        }
        for (drop in drops) {
            if (!drop.active) continue
            var s = sin(drop.phase).toFloat() * drop.amplitude
            if (drop.click > 0) {
                s += rng.bipolar() * drop.amplitude * 0.6f
                drop.click--
            }
            drop.phase += drop.step
            drop.amplitude *= drop.decay
            if (drop.amplitude < SILENT) drop.active = false
            l += s * drop.panLeft
            r += s * drop.panRight
        }
        left = l
        right = r
    }

    private fun spawn(gust: Float) {
        val drop = drops.firstOrNull { !it.active } ?: return
        val size = rng.unit()
        val frequency = 1_700f + 4_800f * (1f - size) * rng.range(0.7f, 1f)
        val u = rng.unit()
        drop.active = true
        drop.phase = 0.0
        drop.step = 2.0 * PI * frequency / sampleRate
        drop.amplitude = (0.024f + 0.18f * u * u * u * u) * gust
        drop.decay = decayPerSample(0.0015f + 0.007f * size, sampleRate)
        val pan = rng.unit()
        drop.panLeft = cos(pan * PI / 2).toFloat()
        drop.panRight = sin(pan * PI / 2).toFloat()
        drop.click = (sampleRate / 3_000)
    }

    private companion object {
        const val MAX_DROPS = 48
        const val DROPS_PER_SECOND = 55f
        const val BED = 0.95f
        const val RUMBLE = 0.16f
        const val SILENT = 1e-4f
    }
}

/**
 * Ocean surf: brown noise (the roar) plus pink "foam", shaped by a slow wave envelope (each wave
 * 8–13 s, random strength) that also opens a low-pass filter at the crest so breaking waves sound
 * brighter. The right channel lags slightly for width.
 */
internal class Ocean(sampleRate: Int, seed: Long) : StereoGenerator(sampleRate, seed) {
    private val brownL = BrownFilter()
    private val brownR = BrownFilter()
    private val pinkL = PinkFilter()
    private val pinkR = PinkFilter()
    private val lowL = OnePoleLowPass(400f, sampleRate)
    private val lowR = OnePoleLowPass(400f, sampleRate)
    private val foamHighL = OnePoleHighPass(1_400f, sampleRate)
    private val foamHighR = OnePoleHighPass(1_400f, sampleRate)
    private val waveL = Wave()
    private val waveR = Wave().also { it.phase = -LAG }
    private val smoothL = OnePoleLowPass(8f, sampleRate)
    private val smoothR = OnePoleLowPass(8f, sampleRate)
    private var counter = 0

    private inner class Wave {
        var phase = 0f
        var step = 1f / (10f * sampleRate)
        var attack = 0.42f
        var strength = 0.85f

        /** 0..1 envelope of the current wave. */
        fun next(): Float {
            phase += step
            if (phase >= 1f) {
                phase -= 1f
                step = 1f / (rng.range(8f, 13f) * sampleRate)
                attack = rng.range(0.35f, 0.5f)
                strength = rng.range(0.6f, 1f)
            }
            if (phase < 0f) return FLOOR
            val shape = if (phase < attack) {
                ((1.0 - cos(PI * phase / attack)) / 2.0).toFloat()
            } else {
                exp(-3.2f * (phase - attack) / (1f - attack))
            }
            return FLOOR + (1f - FLOOR) * shape * strength
        }
    }

    override fun frame() {
        val envL = smoothL.process(waveL.next())
        val envR = smoothR.process(waveR.next())
        if (counter++ % FILTER_UPDATE == 0) {
            lowL.setCutoff(260f + 2_300f * envL * envL)
            lowR.setCutoff(260f + 2_300f * envR * envR)
        }
        val roarL = lowL.process(brownL.process(rng.bipolar()) * 0.9f + pinkL.process(rng.bipolar()) * 0.5f)
        val roarR = lowR.process(brownR.process(rng.bipolar()) * 0.9f + pinkR.process(rng.bipolar()) * 0.5f)
        val foamL = foamHighL.process(rng.bipolar()) * envL * envL * envL * FOAM
        val foamR = foamHighR.process(rng.bipolar()) * envR * envR * envR * FOAM
        left = (roarL * envL) * LEVEL + foamL
        right = (roarR * envR) * LEVEL + foamR
    }

    private companion object {
        const val FLOOR = 0.14f
        const val LAG = 0.035f
        const val LEVEL = 1.45f
        const val FOAM = 0.08f
        const val FILTER_UPDATE = 32
    }
}

/**
 * A room fan: broadband brown/pink "whoosh" with a faint blade-rate flutter, plus the low hum of
 * its motor (100 Hz and two harmonics, drifting slightly so it never sounds like a pure test tone).
 */
internal class Fan(sampleRate: Int, seed: Long) : StereoGenerator(sampleRate, seed) {
    private val brownL = BrownFilter()
    private val brownR = BrownFilter()
    private val pinkL = PinkFilter()
    private val pinkR = PinkFilter()
    // The airflow is a mid-range whoosh: little deep rumble (that is where the motor hums) and no hiss.
    private val highL = OnePoleHighPass(160f, sampleRate)
    private val highR = OnePoleHighPass(160f, sampleRate)
    private val lowL = OnePoleLowPass(1_600f, sampleRate)
    private val lowR = OnePoleLowPass(1_600f, sampleRate)
    private val flutter = SineOscillator(sampleRate)
    private val hum1 = SineOscillator(sampleRate)
    private val hum2 = SineOscillator(sampleRate, 0.7)
    private val hum3 = SineOscillator(sampleRate, 1.9)
    private val drift = Wander(rng, -0.4f, 0.4f, 4f, 10f, sampleRate)

    override fun frame() {
        val am = 1f + 0.045f * flutter.next(BLADE_HZ)
        val f0 = HUM_HZ + drift.next()
        val hum = hum1.next(f0) * 0.045f + hum2.next(2 * f0) * 0.016f + hum3.next(3 * f0) * 0.006f
        val l = lowL.process(highL.process(brownL.process(rng.bipolar()) * 0.6f + pinkL.process(rng.bipolar()) * 0.7f))
        val r = lowR.process(highR.process(brownR.process(rng.bipolar()) * 0.6f + pinkR.process(rng.bipolar()) * 0.7f))
        left = l * am * LEVEL + hum
        right = r * am * LEVEL + hum
    }

    private companion object {
        const val HUM_HZ = 100f
        const val BLADE_HZ = 23f
        const val LEVEL = 1.35f
    }
}

/**
 * A fireplace: the low roar of the flames (brown noise with a slow flicker), a little hiss, and
 * crackles: short noise impulses arriving at random (often in quick clusters) plus the odd
 * deeper pop of a log.
 */
internal class Fireplace(sampleRate: Int, seed: Long) : StereoGenerator(sampleRate, seed) {
    private val brownL = BrownFilter()
    private val brownR = BrownFilter()
    private val roarLowL = OnePoleLowPass(420f, sampleRate)
    private val roarLowR = OnePoleLowPass(420f, sampleRate)
    private val pink = PinkFilter()
    private val hissHigh = OnePoleHighPass(2_600f, sampleRate)
    private val crackleHigh = OnePoleHighPass(900f, sampleRate)
    private val flicker = Wander(rng, 0.55f, 1f, 0.25f, 1.2f, sampleRate)
    private val events = Array(MAX_EVENTS) { Crackle() }
    private var untilNext = 0f
    private var untilPop = 0f

    private class Crackle {
        var active = false
        var amplitude = 0f
        var decay = 0f
        var tone = false
        var phase = 0.0
        var step = 0.0
        var panLeft = 0f
        var panRight = 0f
    }

    override fun frame() {
        val f = flicker.next()
        var l = roarLowL.process(brownL.process(rng.bipolar())) * ROAR * f
        var r = roarLowR.process(brownR.process(rng.bipolar())) * ROAR * f
        val hiss = hissHigh.process(pink.process(rng.bipolar())) * HISS * f
        l += hiss
        r += hiss

        untilNext -= 1f
        if (untilNext <= 0f) {
            spawnCrackle()
            // Crackles come in clusters: often a quick follow-up, otherwise a longer pause.
            untilNext = if (rng.chance(0.4f)) rng.range(0.002f, 0.045f) * sampleRate else rng.exponential(sampleRate / CRACKLES_PER_SECOND)
        }
        untilPop -= 1f
        if (untilPop <= 0f) {
            spawnPop()
            untilPop = rng.exponential(sampleRate / POPS_PER_SECOND)
        }
        var crackleL = 0f
        var crackleR = 0f
        for (e in events) {
            if (!e.active) continue
            val s = if (e.tone) {
                val v = (sin(e.phase).toFloat() * 0.8f + rng.bipolar() * 0.2f) * e.amplitude
                e.phase += e.step
                v
            } else {
                rng.bipolar() * e.amplitude
            }
            e.amplitude *= e.decay
            if (e.amplitude < SILENT) e.active = false
            crackleL += s * e.panLeft
            crackleR += s * e.panRight
        }
        val crackle = crackleHigh.process((crackleL + crackleR) * 0.5f)
        // The high-passed mono bus keeps the snap; the panned dry part keeps the position.
        left = l + crackle * 0.6f + crackleL * 0.4f
        right = r + crackle * 0.6f + crackleR * 0.4f
    }

    private fun free(): Crackle? = events.firstOrNull { !it.active }

    private fun spawnCrackle() {
        val e = free() ?: return
        val u = rng.unit()
        e.active = true
        e.tone = false
        e.amplitude = 0.03f + 0.45f * u * u * u
        e.decay = decayPerSample(rng.range(0.0003f, 0.0025f), sampleRate)
        pan(e)
    }

    private fun spawnPop() {
        val e = free() ?: return
        e.active = true
        e.tone = true
        e.phase = 0.0
        e.step = 2.0 * PI * rng.range(140f, 420f) / sampleRate
        e.amplitude = rng.range(0.12f, 0.3f)
        e.decay = decayPerSample(rng.range(0.008f, 0.02f), sampleRate)
        pan(e)
    }

    private fun pan(e: Crackle) {
        val p = rng.range(0.2f, 0.8f)
        e.panLeft = cos(p * PI / 2).toFloat()
        e.panRight = sin(p * PI / 2).toFloat()
    }

    private companion object {
        const val MAX_EVENTS = 24
        const val CRACKLES_PER_SECOND = 5f
        const val POPS_PER_SECOND = 0.22f
        const val ROAR = 1.4f
        const val HISS = 0.05f
        const val SILENT = 1e-4f
    }
}

/**
 * A summer night in the forest: a soft pink-noise bed (wind in the leaves) and three crickets.
 * Each cricket chirps at its own pitch (4.2–5.4 kHz), rhythm and distance: chirps of 2–4 short
 * pulses, a little timing jitter, and an occasional rest.
 */
internal class ForestNight(sampleRate: Int, seed: Long) : StereoGenerator(sampleRate, seed) {
    private val pinkL = PinkFilter()
    private val pinkR = PinkFilter()
    private val lowL = OnePoleLowPass(1_100f, sampleRate)
    private val lowR = OnePoleLowPass(1_100f, sampleRate)
    private val wind = Wander(rng, 0.45f, 0.95f, 2f, 7f, sampleRate)
    private val crickets = Array(3) { index -> Cricket(index) }

    private inner class Cricket(index: Int) {
        private val oscillator = SineOscillator(sampleRate, index * 1.3)
        private val frequency = rng.range(4_200f, 5_400f)
        private val pulseSamples = (rng.range(0.012f, 0.022f) * sampleRate).toInt()
        private val gapSamples = (pulseSamples * rng.range(0.8f, 1.3f)).toInt()
        private val pulsesPerChirp = 2 + (rng.unit() * 3).toInt().coerceAtMost(2)
        private val chirpInterval = rng.range(0.45f, 1.1f)
        private val level = rng.range(0.042f, 0.09f) * (1f - index * 0.18f)
        private val pan = rng.range(0.15f, 0.85f)
        private val panLeft = cos(pan * PI / 2).toFloat()
        private val panRight = sin(pan * PI / 2).toFloat()
        private var untilChirp = (rng.range(0.05f, 1f) * sampleRate).toInt()
        private var position = -1

        fun next(): Float {
            if (position < 0) {
                if (--untilChirp > 0) return 0f
                position = 0
            }
            val period = pulseSamples + gapSamples
            val pulse = position / period
            val inPulse = position % period
            position++
            if (pulse >= pulsesPerChirp) {
                position = -1
                untilChirp = if (rng.chance(REST_CHANCE)) {
                    (rng.range(2f, 6f) * sampleRate).toInt()
                } else {
                    (chirpInterval * rng.range(0.92f, 1.08f) * sampleRate).toInt() - pulsesPerChirp * period
                }.coerceAtLeast(1)
                return 0f
            }
            if (inPulse >= pulseSamples) {
                oscillator.next(frequency)
                return 0f
            }
            val env = sin(PI * inPulse / pulseSamples).toFloat()
            return oscillator.next(frequency) * env * env * level
        }

        fun mix(sample: Float) {
            left += sample * panLeft
            right += sample * panRight
        }
    }

    override fun frame() {
        val w = wind.next()
        left = lowL.process(pinkL.process(rng.bipolar())) * BED * w
        right = lowR.process(pinkR.process(rng.bipolar())) * BED * w
        for (cricket in crickets) cricket.mix(cricket.next())
    }

    private companion object {
        const val BED = 0.9f
        const val REST_CHANCE = 0.05f
    }
}
