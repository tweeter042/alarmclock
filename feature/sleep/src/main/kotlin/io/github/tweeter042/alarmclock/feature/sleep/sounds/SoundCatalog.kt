package io.github.tweeter042.alarmclock.feature.sleep.sounds

import androidx.annotation.StringRes
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.feature.sleep.R

/** Display names and one-line descriptions of the [SleepSound]s, in tile order. */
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
