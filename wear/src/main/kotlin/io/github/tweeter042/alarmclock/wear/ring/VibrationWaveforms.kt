package io.github.tweeter042.alarmclock.wear.ring

import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern

/**
 * A waveform for `VibrationEffect.createWaveform(timings, amplitudes, repeat)`: segment i lasts
 * [timings]`[i]` ms at amplitude [amplitudes]`[i]` (0 = off); loops from [repeatIndex] (-1 = plays once).
 */
class Waveform(val timings: LongArray, val amplitudes: IntArray, val repeatIndex: Int) {
    /** Length of one repeating cycle in ms (0 for a waveform that plays once). */
    val cycleMillis: Long get() = if (repeatIndex < 0) 0L else timings.drop(repeatIndex).sum()

    /** Length of the whole waveform once through, in ms. */
    val totalMillis: Long get() = timings.sum()
}

/**
 * The alarm's vibration pattern on the wrist (pure, unit tested). Same rhythms as the phone,
 * a little longer and always at full strength: a watch motor is small and has to wake a sleeper.
 */
object VibrationWaveforms {
    private const val MAX = 255

    fun of(pattern: VibrationPattern): Waveform = when (pattern) {
        VibrationPattern.BASIC -> build { on(900); off(600) }
        VibrationPattern.HEARTBEAT -> build { on(160); off(120); on(240); off(800) }
        VibrationPattern.RAPID -> build { on(180); off(140) }
        VibrationPattern.WAVE -> build {
            listOf(90, 140, 190, 230, 255).forEach { on(140, it) }
            listOf(230, 190, 140, 90).forEach { on(140, it) }
            off(450)
        }
        VibrationPattern.SOS -> build {
            repeat(3) { on(DOT); off(GAP) }
            off(LETTER_GAP - GAP)
            repeat(3) { on(DASH); off(GAP) }
            off(LETTER_GAP - GAP)
            repeat(3) { on(DOT); off(GAP) }
            off(WORD_GAP - GAP)
        }
        VibrationPattern.TICK_TOCK -> build { on(90); off(600); on(90, 180); off(600) }
        VibrationPattern.ESCALATING -> build {
            listOf(110, 170, 220).forEach { on(500, it); off(600) }
            repeatFromHere()
            on(900); off(400)
        }
    }

    /**
     * [pattern] played once for [durationMillis] (its opening, then its cycle again and again) and
     * then off by itself: a one-shot waveform (repeat index -1) for the test vibration.
     */
    fun finite(pattern: VibrationPattern, durationMillis: Long): Waveform {
        val base = of(pattern)
        if (base.cycleMillis <= 0L || durationMillis <= 0L) return Waveform(longArrayOf(0L), intArrayOf(0), -1)
        val timings = ArrayList<Long>()
        val amplitudes = ArrayList<Int>()
        var total = 0L
        val cycle = base.repeatIndex until base.timings.size
        val order = (0 until base.repeatIndex).asSequence() + generateSequence { cycle }.flatMap { it.asSequence() }
        for (i in order) {
            val ms = minOf(base.timings[i], durationMillis - total)
            timings += ms
            amplitudes += base.amplitudes[i]
            total += ms
            if (total >= durationMillis) break
        }
        return Waveform(timings.toLongArray(), amplitudes.toIntArray(), -1)
    }

    private const val DOT = 220L
    private const val DASH = 650L
    private const val GAP = 200L
    private const val LETTER_GAP = 600L
    private const val WORD_GAP = 1_400L

    private class Builder {
        val timings = ArrayList<Long>()
        val amplitudes = ArrayList<Int>()
        var repeatIndex = 0

        fun on(ms: Long, amplitude: Int = MAX) {
            timings += ms
            amplitudes += amplitude
        }

        fun on(ms: Int, amplitude: Int = MAX) = on(ms.toLong(), amplitude)

        fun off(ms: Long) {
            if (amplitudes.isNotEmpty() && amplitudes.last() == 0 && timings.size > repeatIndex) {
                timings[timings.lastIndex] = timings.last() + ms
            } else {
                timings += ms
                amplitudes += 0
            }
        }

        fun off(ms: Int) = off(ms.toLong())

        fun repeatFromHere() {
            repeatIndex = timings.size
        }
    }

    private inline fun build(block: Builder.() -> Unit): Waveform {
        val b = Builder().apply(block)
        return Waveform(b.timings.toLongArray(), b.amplitudes.toIntArray(), b.repeatIndex)
    }
}
