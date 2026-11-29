package io.github.tweeter042.alarmclock.feature.sleep.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.tweeter042.alarmclock.core.designsystem.component.LocalContainerColor
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppColors
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType

/**
 * Colours of the sleep charts, derived from the theme palette and kept visible on the card they
 * sit on (at least 3:1 against it), so every theme and palette, light or dark, works.
 */
@Immutable
internal data class SleepChartColors(
    val bar: Color,
    val estimated: Color,
    val goal: Color,
    val grid: Color,
    val label: Color,
    val band: Color,
    val deep: Color,
    val light: Color,
    val rem: Color,
    val awake: Color,
    val asleep: Color,
    val outOfBed: Color,
    val unknown: Color,
) {
    fun stage(type: SleepStageType): Color = when (type) {
        SleepStageType.DEEP -> deep
        SleepStageType.LIGHT -> light
        SleepStageType.REM -> rem
        SleepStageType.AWAKE -> awake
        SleepStageType.SLEEPING -> asleep
        SleepStageType.OUT_OF_BED -> outOfBed
        SleepStageType.UNKNOWN -> unknown
    }
}

@Composable
internal fun rememberSleepChartColors(): SleepChartColors {
    val colors = AppTheme.colors
    val container = LocalContainerColor.current.takeIf { it != Color.Unspecified && it.alpha >= 1f } ?: colors.surface
    return remember(colors, container) { chartColors(colors, container) }
}

internal fun chartColors(c: AppColors, container: Color): SleepChartColors {
    fun visible(color: Color, min: Float = 3f) = ColorContrast.ensure(color, container, min)
    val deep = visible(c.primary)
    val light = lerp(deep, container, 0.45f)
    // Awake is the warning colour, unless the palette's warning is too close to its primary (the
    // warm Sand / Sepia palettes): then the next role that stands apart, else the most different one.
    val awakeCandidates = listOf(c.warning, c.error, c.accent, c.secondary, c.success).map { visible(it, min = 2f) }
    val awake = awakeCandidates.firstOrNull { candidate -> distinct(candidate, deep) && distinct(candidate, light) }
        ?: awakeCandidates.maxBy { candidate -> minOf(colorDistance(candidate, deep), colorDistance(candidate, light)) }
    // REM gets its own hue: whichever of secondary / accent stands out most from the other stages.
    // Monochrome palettes have none, so REM becomes the lightest step of the ramp deep → light → REM.
    val others = listOf(deep, light, awake)
    fun score(candidate: Color) = others.minOf { colorDistance(candidate, it) }
    val rem = listOf(c.secondary, c.accent)
        .map { visible(it, min = 2f) }
        .filter { candidate -> others.all { distinct(candidate, it) } }
        .maxByOrNull(::score)
        ?: listOf(lerp(deep, container, 0.75f), visible(c.success, min = 2f), visible(c.error, min = 2f), c.onSurfaceVariant)
            .let { fallbacks -> fallbacks.firstOrNull { candidate -> others.all { distinct(candidate, it) } } ?: fallbacks.maxBy(::score) }
    return SleepChartColors(
        bar = deep,
        estimated = lerp(deep, container, 0.55f),
        goal = visible(c.accent.takeIf { ColorContrast.ratio(it, deep) >= 1.3f } ?: c.onSurfaceVariant),
        grid = c.outlineVariant,
        label = c.onSurfaceVariant,
        band = deep.copy(alpha = 0.14f),
        deep = deep,
        light = light,
        rem = rem,
        awake = awake,
        asleep = lerp(deep, container, 0.3f),
        outOfBed = lerp(awake, container, 0.4f),
        unknown = c.outlineVariant,
    )
}

/** Two stage colours can be told apart by lightness (contrast ratio) or by hue (RGB distance). */
private fun distinct(a: Color, b: Color): Boolean = ColorContrast.ratio(a, b) >= 1.4f || colorDistance(a, b) >= 0.3f

/** Euclidean distance in RGB (0 = same, √3 = black vs white). */
private fun colorDistance(a: Color, b: Color): Float {
    val dr = a.red - b.red
    val dg = a.green - b.green
    val db = a.blue - b.blue
    return kotlin.math.sqrt(dr * dr + dg * dg + db * db)
}
