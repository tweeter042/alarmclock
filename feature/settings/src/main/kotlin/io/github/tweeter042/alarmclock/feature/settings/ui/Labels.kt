package io.github.tweeter042.alarmclock.feature.settings.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.preview.isThaiLocale
import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones
import io.github.tweeter042.alarmclock.core.model.alarm.ButtonAction
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.font.FontCategory
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.settings.YearStyle
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** A language's name in that language ("English", "ไทย"), the same in every UI language. */
@StringRes
internal fun AppLanguage.nativeNameRes(): Int = when (this) {
    AppLanguage.ENGLISH -> R.string.settings_language_english_native
    AppLanguage.THAI -> R.string.settings_language_thai_native
}

/** A language's name in the current UI language ("Thai" / "ภาษาไทย"). */
@StringRes
internal fun AppLanguage.localNameRes(): Int = when (this) {
    AppLanguage.ENGLISH -> R.string.settings_language_english
    AppLanguage.THAI -> R.string.settings_language_thai
}

@StringRes
internal fun DarkModePref.labelRes(): Int = when (this) {
    DarkModePref.SYSTEM -> R.string.settings_dark_mode_system
    DarkModePref.LIGHT -> R.string.settings_dark_mode_light
    DarkModePref.DARK -> R.string.settings_dark_mode_dark
}

@StringRes
internal fun TimeFormatPref.labelRes(): Int = when (this) {
    TimeFormatPref.SYSTEM -> R.string.settings_time_format_system
    TimeFormatPref.H12 -> R.string.settings_time_format_12
    TimeFormatPref.H24 -> R.string.settings_time_format_24
}

@StringRes
internal fun YearStyle.labelRes(): Int = when (this) {
    YearStyle.GREGORIAN -> R.string.settings_year_gregorian
    YearStyle.BUDDHIST -> R.string.settings_year_buddhist
}

@StringRes
internal fun NumeralStyle.labelRes(): Int = when (this) {
    NumeralStyle.ARABIC -> R.string.settings_numerals_arabic
    NumeralStyle.THAI -> R.string.settings_numerals_thai
}

@StringRes
internal fun TemperatureUnit.labelRes(): Int = when (this) {
    TemperatureUnit.CELSIUS -> R.string.settings_temperature_celsius
    TemperatureUnit.FAHRENHEIT -> R.string.settings_temperature_fahrenheit
}

@StringRes
internal fun VibrationPattern.labelRes(): Int = when (this) {
    VibrationPattern.BASIC -> R.string.settings_vibration_basic
    VibrationPattern.HEARTBEAT -> R.string.settings_vibration_heartbeat
    VibrationPattern.RAPID -> R.string.settings_vibration_rapid
    VibrationPattern.WAVE -> R.string.settings_vibration_wave
    VibrationPattern.SOS -> R.string.settings_vibration_sos
    VibrationPattern.TICK_TOCK -> R.string.settings_vibration_tick_tock
    VibrationPattern.ESCALATING -> R.string.settings_vibration_escalating
}

@StringRes
internal fun SnoozeMode.labelRes(): Int = when (this) {
    SnoozeMode.FIXED -> R.string.settings_snooze_mode_fixed
    SnoozeMode.DECREASING -> R.string.settings_snooze_mode_decreasing
    SnoozeMode.MISSION_TO_SNOOZE -> R.string.settings_snooze_mode_mission
    SnoozeMode.HARDER_EACH_TIME -> R.string.settings_snooze_mode_harder
}

@StringRes
internal fun SnoozeMode.descriptionRes(): Int = when (this) {
    SnoozeMode.FIXED -> R.string.settings_snooze_mode_fixed_desc
    SnoozeMode.DECREASING -> R.string.settings_snooze_mode_decreasing_desc
    SnoozeMode.MISSION_TO_SNOOZE -> R.string.settings_snooze_mode_mission_desc
    SnoozeMode.HARDER_EACH_TIME -> R.string.settings_snooze_mode_harder_desc
}

@StringRes
internal fun ButtonAction.labelRes(): Int = when (this) {
    ButtonAction.NONE -> R.string.settings_button_none
    ButtonAction.SNOOZE -> R.string.settings_button_snooze
    ButtonAction.DISMISS -> R.string.settings_button_dismiss
}

@StringRes
internal fun AutoAction.labelRes(): Int = when (this) {
    AutoAction.SNOOZE -> R.string.settings_auto_action_snooze
    AutoAction.DISMISS -> R.string.settings_auto_action_dismiss
}

@StringRes
internal fun WatchRingMode.labelRes(): Int = when (this) {
    WatchRingMode.PHONE_AND_WATCH -> R.string.settings_watch_mode_both
    WatchRingMode.WATCH_ONLY -> R.string.settings_watch_mode_watch
    WatchRingMode.PHONE_ONLY -> R.string.settings_watch_mode_phone
}

@StringRes
internal fun WatchRingMode.descriptionRes(): Int = when (this) {
    WatchRingMode.PHONE_AND_WATCH -> R.string.settings_watch_mode_both_desc
    WatchRingMode.WATCH_ONLY -> R.string.settings_watch_mode_watch_desc
    WatchRingMode.PHONE_ONLY -> R.string.settings_watch_mode_phone_desc
}

@StringRes
internal fun FontCategory.labelRes(): Int = when (this) {
    FontCategory.SANS -> DsR.string.ds_font_category_sans
    FontCategory.SERIF -> DsR.string.ds_font_category_serif
    FontCategory.MONO -> DsR.string.ds_font_category_mono
    FontCategory.DISPLAY -> DsR.string.ds_font_category_display
    FontCategory.HANDWRITING -> DsR.string.ds_font_category_handwriting
    FontCategory.PIXEL -> DsR.string.ds_font_category_pixel
}

/** A bundled tone's name in the UI language. */
@Composable
@ReadOnlyComposable
internal fun toneName(toneId: String): String {
    val tone = BuiltInTones.byId(toneId) ?: BuiltInTones.byId(BuiltInTones.DEFAULT_ID)
    return when {
        tone == null -> toneId
        isThaiLocale() -> tone.nameTh
        else -> tone.nameEn
    }
}

/** The name of an alarm sound, whatever its source. */
@Composable
@ReadOnlyComposable
internal fun soundName(sound: SoundConfig): String = when {
    sound.vibrateOnly -> stringResource(R.string.settings_sound_vibrate_only)
    else -> when (val source = sound.source) {
        is SoundSource.BuiltIn -> toneName(source.toneId)
        is SoundSource.SystemRingtone -> source.title
        is SoundSource.LocalFile -> source.title
        is SoundSource.Playlist -> stringResource(R.string.settings_sound_playlist)
        is SoundSource.Spotify -> source.title
    }
}
