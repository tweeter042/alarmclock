package io.github.tweeter042.alarmclock.feature.alarms.model

import kotlin.math.sqrt

/**
 * Chooses the group colours (the dot of a group header and the swatches of the group editor) from
 * the theme's colour roles, so they follow every theme and palette (pure; unit tested).
 *
 * Roles can coincide (in Minimal "Mono" the glow is the accent; in Terminal most roles are one
 * green), so colours are taken in order from the candidate roles, skipping any that would look
 * like one already taken or like the page / card behind it.
 */
object GroupPalette {
    /** Two colours closer than this ("redmean" distance, 0…765) count as the same. */
    const val MIN_DISTANCE = 100.0

    /**
     * The first [count] [candidates] (ARGB, alpha ignored) that differ clearly from each other and
     * from every colour in [backgrounds]. A palette without [count] such roles (Terminal, Retro LCD
     * and other one- or two-hue palettes) is completed with lighter or deeper tints of the picked
     * colours towards the first background: one round of tints per missing set, each round further
     * from the original, so no two swatches are the same and all of them stay in the theme.
     */
    fun pick(candidates: List<Long>, backgrounds: List<Long>, count: Int): List<Long> {
        val picked = ArrayList<Long>(count)
        for (candidate in candidates) {
            if (picked.size == count) break
            if (backgrounds.any { distance(it, candidate) < MIN_DISTANCE }) continue
            if (picked.any { distance(it, candidate) < MIN_DISTANCE }) continue
            picked += candidate
        }
        if (picked.isEmpty()) picked += candidates.firstOrNull() ?: OPAQUE_BLACK
        val base = picked.size
        val missing = count - base
        if (missing <= 0) return picked
        val behind = backgrounds.firstOrNull() ?: OPAQUE_WHITE
        val rounds = (missing + base - 1) / base
        for (i in 0 until missing) {
            val round = i / base
            picked += blend(picked[i % base], behind, tintFraction(round, rounds))
        }
        return picked
    }

    /** How far the tints of [round] (0-based, of [rounds]) move towards the background: 0.5 alone, else 0.3 … 0.65. */
    internal fun tintFraction(round: Int, rounds: Int): Double =
        if (rounds <= 1) 0.5 else FIRST_TINT + (LAST_TINT - FIRST_TINT) * round / (rounds - 1)

    private const val FIRST_TINT = 0.3
    private const val LAST_TINT = 0.65

    /** Perceptual distance of two colours ("redmean" approximation of ΔE on sRGB, 0…765). */
    fun distance(a: Long, b: Long): Double {
        val r1 = channel(a, 16)
        val r2 = channel(b, 16)
        val dr = (r1 - r2).toDouble()
        val dg = (channel(a, 8) - channel(b, 8)).toDouble()
        val db = (channel(a, 0) - channel(b, 0)).toDouble()
        val rMean = (r1 + r2) / 2.0
        return sqrt((2 + rMean / 256) * dr * dr + 4 * dg * dg + (2 + (255 - rMean) / 256) * db * db)
    }

    /** [a] moved [fraction] of the way towards [b] (opaque result). */
    fun blend(a: Long, b: Long, fraction: Double): Long {
        fun mix(shift: Int): Long = Math.round(channel(a, shift) + (channel(b, shift) - channel(a, shift)) * fraction).toLong()
        return OPAQUE_BLACK or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private fun channel(argb: Long, shift: Int): Int = ((argb shr shift) and 0xFF).toInt()

    private const val OPAQUE_BLACK = 0xFF000000L
    private const val OPAQUE_WHITE = 0xFFFFFFFFL
}
