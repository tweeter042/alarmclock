package io.github.tweeter042.alarmclock.feature.sleep.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Fireplace
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Fireplace
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Fireplace
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.sharp.Air
import androidx.compose.material.icons.sharp.BarChart
import androidx.compose.material.icons.sharp.BlurOn
import androidx.compose.material.icons.sharp.Fireplace
import androidx.compose.material.icons.sharp.Forest
import androidx.compose.material.icons.sharp.Grain
import androidx.compose.material.icons.sharp.GraphicEq
import androidx.compose.material.icons.sharp.Waves
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.IconStyle
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound

/**
 * Icons this module needs beyond [AppIcons], picked in the theme's icon style (filled, rounded,
 * outlined or sharp) exactly like [AppIcons] does, so they match every design language.
 */
internal object SleepIcons {
    val Stats: ImageVector
        @Composable @ReadOnlyComposable get() = pick(Icons.Filled.BarChart, Icons.Rounded.BarChart, Icons.Outlined.BarChart, Icons.Sharp.BarChart)

    @Composable
    @ReadOnlyComposable
    fun sound(sound: SleepSound): ImageVector = when (sound) {
        SleepSound.WHITE_NOISE -> pick(Icons.Filled.Grain, Icons.Rounded.Grain, Icons.Outlined.Grain, Icons.Sharp.Grain)
        SleepSound.PINK_NOISE -> pick(Icons.Filled.BlurOn, Icons.Rounded.BlurOn, Icons.Outlined.BlurOn, Icons.Sharp.BlurOn)
        SleepSound.BROWN_NOISE -> pick(Icons.Filled.GraphicEq, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, Icons.Sharp.GraphicEq)
        SleepSound.RAIN -> AppIcons.Rain
        SleepSound.OCEAN -> pick(Icons.Filled.Waves, Icons.Rounded.Waves, Icons.Outlined.Waves, Icons.Sharp.Waves)
        SleepSound.FAN -> pick(Icons.Filled.Air, Icons.Rounded.Air, Icons.Outlined.Air, Icons.Sharp.Air)
        SleepSound.FIREPLACE -> pick(Icons.Filled.Fireplace, Icons.Rounded.Fireplace, Icons.Outlined.Fireplace, Icons.Sharp.Fireplace)
        SleepSound.FOREST_NIGHT -> pick(Icons.Filled.Forest, Icons.Rounded.Forest, Icons.Outlined.Forest, Icons.Sharp.Forest)
    }

    @Composable
    @ReadOnlyComposable
    private fun pick(filled: ImageVector, rounded: ImageVector, outlined: ImageVector, sharp: ImageVector): ImageVector =
        when (AppTheme.iconStyle) {
            IconStyle.Filled -> filled
            IconStyle.Rounded -> rounded
            IconStyle.Outlined -> outlined
            IconStyle.Sharp -> sharp
        }
}
