package io.github.tweeter042.alarmclock.feature.sleep.sounds

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.feature.sleep.R

/** Display names, one-line descriptions and icons of the [SleepSound]s, in tile order. */
object SoundCatalog {
    /** Tile order: the three noise colours, then the nature and room sounds. */
    val ORDER: List<SleepSound> = listOf(
        SleepSound.WHITE_NOISE,
        SleepSound.PINK_NOISE,
        SleepSound.BROWN_NOISE,
        SleepSound.RAIN,
        SleepSound.OCEAN,
        SleepSound.FAN,
        SleepSound.FIREPLACE,
        SleepSound.FOREST_NIGHT,
    )

    @StringRes
    fun nameRes(sound: SleepSound): Int = when (sound) {
        SleepSound.WHITE_NOISE -> R.string.sleep_sound_white
        SleepSound.PINK_NOISE -> R.string.sleep_sound_pink
        SleepSound.BROWN_NOISE -> R.string.sleep_sound_brown
        SleepSound.RAIN -> R.string.sleep_sound_rain
        SleepSound.OCEAN -> R.string.sleep_sound_ocean
        SleepSound.FAN -> R.string.sleep_sound_fan
        SleepSound.FIREPLACE -> R.string.sleep_sound_fireplace
        SleepSound.FOREST_NIGHT -> R.string.sleep_sound_forest
    }

    /** The sound's symbol, from [AppIcons] (so it follows the theme's icon style). */
    @Composable
    @ReadOnlyComposable
    fun icon(sound: SleepSound): ImageVector = when (sound) {
        SleepSound.WHITE_NOISE -> AppIcons.Grain
        SleepSound.PINK_NOISE -> AppIcons.BlurOn
        SleepSound.BROWN_NOISE -> AppIcons.GraphicEq
        SleepSound.RAIN -> AppIcons.Rain
        SleepSound.OCEAN -> AppIcons.Waves
        SleepSound.FAN -> AppIcons.Air
        SleepSound.FIREPLACE -> AppIcons.Fireplace
        SleepSound.FOREST_NIGHT -> AppIcons.Forest
    }

    @StringRes
    fun descriptionRes(sound: SleepSound): Int = when (sound) {
        SleepSound.WHITE_NOISE -> R.string.sleep_sound_white_desc
        SleepSound.PINK_NOISE -> R.string.sleep_sound_pink_desc
        SleepSound.BROWN_NOISE -> R.string.sleep_sound_brown_desc
        SleepSound.RAIN -> R.string.sleep_sound_rain_desc
        SleepSound.OCEAN -> R.string.sleep_sound_ocean_desc
        SleepSound.FAN -> R.string.sleep_sound_fan_desc
        SleepSound.FIREPLACE -> R.string.sleep_sound_fireplace_desc
        SleepSound.FOREST_NIGHT -> R.string.sleep_sound_forest_desc
    }
}
