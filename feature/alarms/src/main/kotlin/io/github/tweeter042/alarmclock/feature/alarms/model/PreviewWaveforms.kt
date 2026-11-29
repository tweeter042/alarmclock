package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern

/**
 * A short, non-repeating rendition of a [VibrationPattern] for the editor's preview: segment i
 * lasts [timings]`[i]` ms at amplitude [amplitudes]`[i]` (0 = off, 1..255).
 */
class PreviewWaveform(val timings: LongArray, val amplitudes: IntArray) {
    val totalMillis: Long get() = timings.sum()
}

/**
 * The preview waveforms of the vibration patterns. They follow the ring engine's waveforms
 * (core:alarm VibrationWaveforms, which is internal to the engine) and play each repeating cycle
 * until about [PREVIEW_MILLIS] have passed, so the user feels the rhythm without a long buzz.
 * Pure and unit tested.
 */
object PreviewWaveforms {
    const val PREVIEW_MILLIS = 3_200L
    private const val MAX = 255

    fun of(pattern: VibrationPattern): PreviewWaveform {
        val (intro, cycle) = cycleOf(pattern)
        val timings = ArrayList<Long>()
        val amplitudes = ArrayList<Int>()
        intro.forEach { (ms, amp) -> timings += ms; amplitudes += amp }
        var total = timings.sum()
        do {
            cycle.forEach { (ms, amp) -> timings += ms; amplitudes += amp }
            total += cycle.sumOf { it.first }
        } while (total < PREVIEW_MILLIS)
        // Never end on a pause: drop trailing off-segments.
        while (amplitudes.isNotEmpty() && amplitudes.last() == 0) {
            timings.removeAt(timings.lastIndex)
            amplitudes.removeAt(amplitudes.lastIndex)
        }
        return PreviewWaveform(timings.toLongArray(), amplitudes.toIntArray())
    }

    /** (intro, repeating cycle) as (milliseconds, amplitude) segments. */
    private fun cycleOf(pattern: VibrationPattern): Pair<List<Pair<Long, Int>>, List<Pair<Long, Int>>> = when (pattern) {
        VibrationPattern.BASIC -> emptyList<Pair<Long, Int>>() to listOf(800L to MAX, 800L to 0)
        VibrationPattern.HEARTBEAT -> emptyList<Pair<Long, Int>>() to listOf(120L to MAX, 120L to 0, 180L to 170, 900L to 0)
        VibrationPattern.RAPID -> emptyList<Pair<Long, Int>>() to listOf(150L to MAX, 150L to 0)
        VibrationPattern.WAVE -> {
            val steps = listOf(40, 80, 120, 160, 200, 230, 255)
            emptyList<Pair<Long, Int>>() to (steps.map { 110L to it } + steps.reversed().map { 110L to it } + listOf(500L to 0))
        }
        VibrationPattern.SOS -> {
            val dot = 200L
            val dash = 600L
            val gap = 200L
            val letter = 600L
            val word = 1_400L
            fun letterOf(on: Long, last: Long) = listOf(on to MAX, gap to 0, on to MAX, gap to 0, on to MAX, last to 0)
            emptyList<Pair<Long, Int>>() to (letterOf(dot, letter) + letterOf(dash, letter) + letterOf(dot, word))
        }
        VibrationPattern.TICK_TOCK -> emptyList<Pair<Long, Int>>() to listOf(60L to MAX, 940L to 0, 60L to 140, 940L to 0)
        VibrationPattern.ESCALATING ->
            listOf(500L to 64, 700L to 0, 500L to 128, 700L to 0, 500L to 192, 700L to 0) to listOf(700L to MAX, 500L to 0)
    }
}
