package io.github.tweeter042.alarmclock.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Colours for categories (alarm groups, tags, chart series), derived from the theme so they fit
 * every design language and palette, and chosen to look clearly different from each other and
 * stay visible on cards and the page. Use them through `AppTheme.colors.categorical(count)` /
 * `categorical(index, count)`.
 *
 * The theme's own roles come first (accent, success, warning, primary, glow, secondary, error,
 * clock digits), each taken only if it differs clearly from the ones already taken and from the
 * backgrounds. Roles often coincide (in Minimal "Mono" the glow is the accent, in Terminal most
 * roles are one phosphor colour), so palettes with few hues continue with graded shades and tints
 * of the taken colours or blends of two, each time the one that differs most from all taken.
 * Distances are CIEDE2000.
 *
 * The result is prefix-stable: the first n colours of `pick(…, count = n + 1)` are those of
 * `pick(…, count = n)`, so a category keeps its colour when more categories are shown. Beyond
 * [MAX_DISTINCT] (or when nothing distinguishable is left) the colours repeat.
 */
internal object CategoricalPalette {

    /** Two theme roles closer than this (CIEDE2000) count as the same colour. */
    const val DISTINCT: Float = 20f

    /** Minimum difference from every background, so a small colour mark stays clearly visible. */
    const val VISIBLE: Float = 20f

    /** Below this, extra colours would look like ones already shown: they repeat instead. */
    const val FALLBACK_FLOOR: Float = 8f

    /** No one tells more small colour marks apart; further categories repeat the colours. */
    const val MAX_DISTINCT: Int = 12

    /**
     * The first [count] colours (opaque) for [roles] in priority order, on [backgrounds] (the
     * first is the main one), with [ink] the page's text colour (shades move towards it, away from
     * the background).
     */
    fun pick(roles: List<Color>, backgrounds: List<Color>, ink: Color, count: Int): List<Color> {
        if (count <= 0) return emptyList()
        val behind = backgrounds.firstOrNull()?.let { if (it.alpha < 1f) it.compositeOver(Color.White) else it } ?: Color.White
        val bgLab = backgrounds.map { ColorDifference.lab(if (it.alpha < 1f) it.compositeOver(behind) else it) }
            .ifEmpty { listOf(ColorDifference.lab(behind)) }
        val inkOpaque = if (ink.alpha < 1f) ink.compositeOver(behind) else ink
        val roleColors = roles.map { if (it.alpha < 1f) it.compositeOver(behind) else it }

        val picked = ArrayList<Color>(count)
        val pickedLab = ArrayList<ColorDifference.Lab>(count)
        fun visible(lab: ColorDifference.Lab) = bgLab.all { ColorDifference.deltaE2000(it, lab) >= VISIBLE }
        fun nearest(lab: ColorDifference.Lab) = pickedLab.minOfOrNull { ColorDifference.deltaE2000(it, lab) } ?: Double.MAX_VALUE
        fun add(color: Color, lab: ColorDifference.Lab) {
            picked += color
            pickedLab += lab
        }

        // 1. The theme's roles, in priority order, that are clearly different from those taken.
        for (role in roleColors) {
            if (picked.size == minOf(count, MAX_DISTINCT)) break
            val lab = ColorDifference.lab(role)
            if (visible(lab) && nearest(lab) >= DISTINCT) add(role, lab)
        }
        // 2. Palettes with few hues: each further colour is the visible candidate (a remaining
        //    role, a shade or tint of a taken colour, or a blend of two) farthest from all taken.
        while (picked.size < minOf(count, MAX_DISTINCT)) {
            val bases = picked.ifEmpty { roleColors.take(1) }
            var best: Color? = null
            var bestLab: ColorDifference.Lab? = null
            var bestDistance = FALLBACK_FLOOR.toDouble()
            for (candidate in roleColors + derived(bases, behind, inkOpaque)) {
                val lab = ColorDifference.lab(candidate)
                if (!visible(lab)) continue
                val distance = nearest(lab)
                if (distance > bestDistance) {
                    best = candidate
                    bestLab = lab
                    bestDistance = distance
                }
            }
            if (best == null || bestLab == null) break
            add(best, bestLab)
        }
        // 3. Nothing distinguishable is left: repeat the colours rather than show look-alikes.
        if (picked.isEmpty()) picked += roleColors.firstOrNull() ?: inkOpaque
        val base = picked.size
        while (picked.size < count) picked += picked[(picked.size - base) % base]
        return picked
    }

    /**
     * Theme-derived candidates in a fixed order: shades towards the ink, tints towards the
     * background, deeper shades, then blends of two taken colours.
     */
    private fun derived(bases: List<Color>, background: Color, ink: Color): List<Color> {
        val out = ArrayList<Color>(bases.size * 4 + bases.size * bases.size / 2)
        bases.forEach { out += it.mix(ink, 0.35f) }
        bases.forEach { out += it.mix(background, 0.4f) }
        bases.forEach { out += it.mix(ink, 0.6f) }
        for (i in bases.indices) for (j in i + 1 until bases.size) out += bases[i].mix(bases[j], 0.5f)
        return out
    }
}

/** CIELAB (D65) and the CIEDE2000 colour difference, for comparing how different colours look. */
internal object ColorDifference {

    data class Lab(val l: Double, val a: Double, val b: Double)

    fun lab(color: Color): Lab {
        fun linear(c: Float): Double = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        val r = linear(color.red)
        val g = linear(color.green)
        val b = linear(color.blue)
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883
        fun f(t: Double): Double = if (t > EPSILON) cbrt(t) else t / (3 * DELTA * DELTA) + 4.0 / 29.0
        return Lab(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
    }

    /** CIEDE2000 ΔE between two colours (alpha ignored); about 2 is just noticeable. */
    fun deltaE2000(a: Color, b: Color): Float = deltaE2000(lab(a), lab(b)).toFloat()

    fun deltaE2000(x: Lab, y: Lab): Double {
        val c1 = sqrt(x.a * x.a + x.b * x.b)
        val c2 = sqrt(y.a * y.a + y.b * y.b)
        val cMean7 = ((c1 + c2) / 2).pow(7)
        val g = 0.5 * (1 - sqrt(cMean7 / (cMean7 + POW25_7)))
        val a1 = x.a * (1 + g)
        val a2 = y.a * (1 + g)
        val c1p = sqrt(a1 * a1 + x.b * x.b)
        val c2p = sqrt(a2 * a2 + y.b * y.b)
        val h1p = hueDegrees(x.b, a1)
        val h2p = hueDegrees(y.b, a2)
        val dl = y.l - x.l
        val dc = c2p - c1p
        val dhp = when {
            c1p * c2p == 0.0 -> 0.0
            abs(h2p - h1p) <= 180 -> h2p - h1p
            h2p - h1p > 180 -> h2p - h1p - 360
            else -> h2p - h1p + 360
        }
        val dh = 2 * sqrt(c1p * c2p) * sin(Math.toRadians(dhp / 2))
        val lMean = (x.l + y.l) / 2
        val cMeanP = (c1p + c2p) / 2
        val hMeanP = when {
            c1p * c2p == 0.0 -> h1p + h2p
            abs(h1p - h2p) <= 180 -> (h1p + h2p) / 2
            h1p + h2p < 360 -> (h1p + h2p + 360) / 2
            else -> (h1p + h2p - 360) / 2
        }
        val t = 1 - 0.17 * cos(Math.toRadians(hMeanP - 30)) + 0.24 * cos(Math.toRadians(2 * hMeanP)) +
            0.32 * cos(Math.toRadians(3 * hMeanP + 6)) - 0.20 * cos(Math.toRadians(4 * hMeanP - 63))
        val lShift = (lMean - 50) * (lMean - 50)
        val sl = 1 + 0.015 * lShift / sqrt(20 + lShift)
        val sc = 1 + 0.045 * cMeanP
        val sh = 1 + 0.015 * cMeanP * t
        val cMeanP7 = cMeanP.pow(7)
        val rt = -2 * sqrt(cMeanP7 / (cMeanP7 + POW25_7)) * sin(Math.toRadians(60 * exp(-((hMeanP - 275) / 25).pow(2))))
        val tl = dl / sl
        val tc = dc / sc
        val th = dh / sh
        return sqrt(tl * tl + tc * tc + th * th + rt * tc * th)
    }

    private fun hueDegrees(b: Double, a: Double): Double {
        if (a == 0.0 && b == 0.0) return 0.0
        val h = Math.toDegrees(atan2(b, a))
        return if (h < 0) h + 360 else h
    }

    private const val DELTA = 6.0 / 29.0
    private const val EPSILON = DELTA * DELTA * DELTA
    private val POW25_7 = 25.0.pow(7)
}
