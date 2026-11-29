package io.github.tweeter042.alarmclock.wear.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Shapes
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload

/** Theme details beyond the Material colour scheme (big clock digits). */
@Immutable
data class WearLook(
    val themeId: ThemeId,
    val clockDigit: Color,
    /** Monospace digits for the segment/terminal/pixel themes, the system face otherwise. */
    val clockFont: FontFamily?,
)

val LocalWearLook = staticCompositionLocalOf { WearLook(ThemeId.MINIMAL, Color.White, null) }

/** Wear Material 3 colours from the phone's palette (see [PaletteMapper]). */
fun PaletteColors.toWearColorScheme(): ColorScheme {
    val c = PaletteMapper.map(this)
    return ColorScheme(
        primary = Color(c.primary),
        primaryDim = Color(c.primaryDim),
        primaryContainer = Color(c.primaryContainer),
        onPrimary = Color(c.onPrimary),
        onPrimaryContainer = Color(c.onPrimaryContainer),
        secondary = Color(c.secondary),
        secondaryDim = Color(c.secondaryDim),
        secondaryContainer = Color(c.secondaryContainer),
        onSecondary = Color(c.onSecondary),
        onSecondaryContainer = Color(c.onSecondaryContainer),
        tertiary = Color(c.tertiary),
        tertiaryDim = Color(c.tertiaryDim),
        tertiaryContainer = Color(c.tertiaryContainer),
        onTertiary = Color(c.onTertiary),
        onTertiaryContainer = Color(c.onTertiaryContainer),
        surfaceContainerLow = Color(c.surfaceContainerLow),
        surfaceContainer = Color(c.surfaceContainer),
        surfaceContainerHigh = Color(c.surfaceContainerHigh),
        onSurface = Color(c.onSurface),
        onSurfaceVariant = Color(c.onSurfaceVariant),
        outline = Color(c.outline),
        outlineVariant = Color(c.outlineVariant),
        background = Color(c.background),
        onBackground = Color(c.onBackground),
        error = Color(c.error),
        errorDim = Color(c.errorDim),
        errorContainer = Color(c.errorContainer),
        onError = Color(c.onError),
        onErrorContainer = Color(c.onErrorContainer),
    )
}

/** Squarer corners for the themes whose identity is hard edges. */
private fun shapesFor(themeId: ThemeId): Shapes? = when (themeId) {
    ThemeId.BRUTAL, ThemeId.PIXEL, ThemeId.TERMINAL, ThemeId.RETRO_LCD -> Shapes(
        extraSmall = RoundedCornerShape(2.dp),
        small = RoundedCornerShape(4.dp),
        medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(16.dp),
    )
    else -> null
}

private fun clockFontFor(themeId: ThemeId): FontFamily? = when (themeId) {
    ThemeId.RETRO_LCD, ThemeId.TERMINAL, ThemeId.PIXEL -> FontFamily.Monospace
    else -> null
}

/**
 * The watch theme: the phone's theme and palette as synced ([appearance]; the default palette
 * before the first sync) on Wear Material 3, in the phone app's [language].
 */
@Composable
fun WearTheme(appearance: WearAppearancePayload?, language: String, content: @Composable () -> Unit) {
    val themeId = appearance?.themeId ?: ThemeId.MINIMAL
    val palette = appearance?.colors ?: PaletteMapper.defaultPalette()
    val scheme = remember(palette) { palette.toWearColorScheme() }
    val look = remember(themeId, palette) {
        WearLook(themeId, Color(PaletteMapper.map(palette).clockDigit), clockFontFor(themeId))
    }
    val base = LocalContext.current
    val localized = remember(base, language) { WatchLocale.localized(base, language) }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalResources provides localized.resources,
        LocalConfiguration provides localized.resources.configuration,
        LocalWearLook provides look,
    ) {
        val shapes = shapesFor(themeId)
        if (shapes != null) {
            MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
        } else {
            MaterialTheme(colorScheme = scheme, content = content)
        }
    }
}
