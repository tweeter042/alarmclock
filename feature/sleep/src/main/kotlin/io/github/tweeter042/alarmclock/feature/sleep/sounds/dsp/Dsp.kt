package io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/*
 * Small, allocation-free DSP building blocks for the procedural sleep sounds. Everything here is
 * plain Kotlin (no Android), deterministic for a seed and tested on the JVM.
 */

/** xorshift64* pseudo-random numbers: fast, deterministic for a seed, plenty good for noise. */
internal class NoiseRandom(seed: Long) {
    private var state: Long = if (seed == 0L) GOLDEN else seed

    fun nextLong(): Long {
        var x = state
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state = x
        return x * MULTIPLIER
    }

    /** Uniform in [0, 1). */
    fun unit(): Float = (nextLong() ushr 40).toFloat() * INV_2_24

    /** Uniform in [-1, 1). */
    fun bipolar(): Float = (nextLong() ushr 40).toFloat() * INV_2_23 - 1f

    /** Uniform in [from, until). */
    fun range(from: Float, until: Float): Float = from + (until - from) * unit()

    /** Waiting time of a Poisson process with the given mean (same unit as [mean]). */
    fun exponential(mean: Float): Float = -mean * ln(1f - unit())

    /** True with probability [p]. */
    fun chance(p: Float): Boolean = unit() < p

    private companion object {
        const val GOLDEN = -0x61C8864680B583EBL
        const val MULTIPLIER = 0x2545F4914F6CDD1DL
        const val INV_2_24 = 1f / (1 shl 24)
        const val INV_2_23 = 1f / (1 shl 23)
    }
}

/** One-pole low-pass (6 dB/oct): `y += a (x - y)`. */
internal class OnePoleLowPass(cutoffHz: Float, private val sampleRate: Int) {
    private var a = coefficient(cutoffHz, sampleRate)
    private var y = 0f

    fun setCutoff(cutoffHz: Float) {
        a = coefficient(cutoffHz, sampleRate)
    }

    fun process(x: Float): Float {
        y += a * (x - y)
        return y
    }

    companion object {
        fun coefficient(cutoffHz: Float, sampleRate: Int): Float =
            (1.0 - exp(-2.0 * PI * cutoffHz.coerceIn(1f, sampleRate * 0.45f) / sampleRate)).toFloat()
    }
}

/** One-pole high-pass (6 dB/oct): the input minus its low-passed part. */
internal class OnePoleHighPass(cutoffHz: Float, sampleRate: Int) {
    private val low = OnePoleLowPass(cutoffHz, sampleRate)
    fun process(x: Float): Float = x - low.process(x)
}

/** RBJ biquad band-pass with 0 dB peak gain at [centerHz]. */
internal class BandPass(centerHz: Float, q: Float, sampleRate: Int) {
    private val b0: Float
    private val b2: Float
    private val a1: Float
    private val a2: Float
    private var x1 = 0f
    private var x2 = 0f
    private var y1 = 0f
    private var y2 = 0f

    init {
        val w0 = 2.0 * PI * centerHz / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = (alpha / a0).toFloat()
        b2 = (-alpha / a0).toFloat()
        a1 = (-2.0 * cos(w0) / a0).toFloat()
        a2 = ((1.0 - alpha) / a0).toFloat()
    }

    fun process(x: Float): Float {
        val y = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y
    }
}

/**
 * Pink noise (-3 dB per octave) from white noise with Paul Kellet's refined filter: within
 * ±0.05 dB of 1/f from about 10 Hz up. Output is scaled to roughly the level of the input.
 */
internal class PinkFilter {
    private var b0 = 0f
    private var b1 = 0f
    private var b2 = 0f
    private var b3 = 0f
    private var b4 = 0f
    private var b5 = 0f
    private var b6 = 0f

    fun process(white: Float): Float {
        b0 = 0.99886f * b0 + white * 0.0555179f
        b1 = 0.99332f * b1 + white * 0.0750759f
        b2 = 0.96900f * b2 + white * 0.1538520f
        b3 = 0.86650f * b3 + white * 0.3104856f
        b4 = 0.55000f * b4 + white * 0.5329522f
        b5 = -0.7616f * b5 - white * 0.0168980f
        val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362f
        b6 = white * 0.115926f
        return pink * 0.11f
    }
}

/**
 * Brown (red) noise (-6 dB per octave) by leaky integration of white noise. The leak keeps it
 * centred (no DC drift) and puts the corner around 150 Hz.
 */
internal class BrownFilter {
    private var last = 0f

    fun process(white: Float): Float {
        last = (last + 0.02f * white) / 1.02f
        return last * 3.5f
    }
}

/**
 * A value that wanders smoothly between random targets in [min]..[max], each glide taking
 * [minSeconds]..[maxSeconds] (smoothstep, so there are no corners you could hear).
 */
internal class Wander(
    private val rng: NoiseRandom,
    private val min: Float,
    private val max: Float,
    private val minSeconds: Float,
    private val maxSeconds: Float,
    private val sampleRate: Int,
) {
    private var from = (min + max) / 2
    private var to = from
    private var t = 1f
    private var step = 1f

    var value: Float = from
        private set

    fun next(): Float {
        t += step
        if (t >= 1f) {
            from = to
            to = rng.range(min, max)
            t = 0f
            step = 1f / (rng.range(minSeconds, maxSeconds) * sampleRate).coerceAtLeast(1f)
        }
        val s = t * t * (3f - 2f * t)
        value = from + (to - from) * s
        return value
    }
}

/** A sine oscillator with a phase accumulator (frequency may change every sample). */
internal class SineOscillator(private val sampleRate: Int, startPhase: Double = 0.0) {
    private var phase = startPhase

    fun next(frequencyHz: Float): Float {
        val value = sin(phase).toFloat()
        phase += TWO_PI * frequencyHz / sampleRate
        if (phase > TWO_PI) phase -= TWO_PI
        return value
    }

    private companion object {
        const val TWO_PI = 2.0 * PI
    }
}

/** Gentle cubic soft clipper: linear-ish below ±0.5, reaches exactly ±1 at ±1.5 and stays there. */
internal fun softClip(x: Float): Float = when {
    x >= 1.5f -> 1f
    x <= -1.5f -> -1f
    x.isNaN() -> 0f
    else -> x - (4f / 27f) * x * x * x
}

/** Per-sample multiplier for an exponential decay to 1/e in [seconds]. */
internal fun decayPerSample(seconds: Float, sampleRate: Int): Float = exp(-1.0 / (seconds * sampleRate).coerceAtLeast(1f)).toFloat()
