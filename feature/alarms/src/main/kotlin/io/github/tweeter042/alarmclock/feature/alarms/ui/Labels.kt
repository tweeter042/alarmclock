package io.github.tweeter042.alarmclock.feature.alarms.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.TextUnit
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.isThaiLocale
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones
import io.github.tweeter042.alarmclock.core.model.alarm.ButtonAction
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmFeature
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorIssue
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupOrdering
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupPalette
import io.github.tweeter042.alarmclock.feature.alarms.model.RepeatMode
import io.github.tweeter042.alarmclock.feature.alarms.model.RotationPreset
import io.github.tweeter042.alarmclock.feature.alarms.model.SpotifyParseError
import io.github.tweeter042.alarmclock.feature.alarms.model.SpotifyType
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Thai is never letter-spaced or slanted (tracking separates tone marks from their consonants). */
internal fun TextStyle.thaiSafe(text: String): TextStyle =
    if (text.any { it in '฀'..'๿' }) copy(letterSpacing = TextUnit.Unspecified, fontStyle = FontStyle.Normal) else this

/**
 * The colour of an [io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup.colorIndex]: one
 * of the theme's colour roles, chosen by [GroupPalette] so that the group colours look different
 * from each other (and from the page) in every theme and palette.
 */
@Composable
@ReadOnlyComposable
internal fun groupColor(colorIndex: Int): Color {
    val c = AppTheme.colors
    val colours = GroupPalette.pick(
        candidates = listOf(c.accent, c.success, c.warning, c.primary, c.glow, c.secondary, c.error, c.clockDigit).map { it.argb() },
        backgrounds = listOf(c.surface, c.background).map { it.argb() },
        count = GroupOrdering.COLOR_COUNT,
    )
    return Color(colours[colorIndex.mod(GroupOrdering.COLOR_COUNT)])
}

private fun Color.argb(): Long = toArgb().toLong() and 0xFFFFFFFFL

// --- Indicators -------------------------------------------------------------------------------

@Composable
internal fun AlarmFeature.icon(): ImageVector = when (this) {
    AlarmFeature.MISSIONS -> AppIcons.Mission
    AlarmFeature.SMART_WAKE -> AppIcons.Sensors
    AlarmFeature.SUNRISE -> AppIcons.Sunrise
    AlarmFeature.WATCH_ONLY -> AppIcons.Watch
    AlarmFeature.PHONE_ONLY -> AppIcons.Phone
    AlarmFeature.HOLIDAYS -> AppIcons.Celebration
    AlarmFeature.BRIEFING -> AppIcons.Speaker
    AlarmFeature.WEATHER -> AppIcons.Rain
    AlarmFeature.AWAKE_CHECK -> AppIcons.CheckCircle
}

@StringRes
internal fun AlarmFeature.labelRes(): Int = when (this) {
    AlarmFeature.MISSIONS -> R.string.alarms_feature_missions
    AlarmFeature.SMART_WAKE -> R.string.alarms_feature_smart_wake
    AlarmFeature.SUNRISE -> R.string.alarms_feature_sunrise
    AlarmFeature.WATCH_ONLY -> R.string.alarms_feature_watch_only
    AlarmFeature.PHONE_ONLY -> R.string.alarms_feature_phone_only
    AlarmFeature.HOLIDAYS -> R.string.alarms_feature_holidays
    AlarmFeature.BRIEFING -> R.string.alarms_feature_briefing
    AlarmFeature.WEATHER -> R.string.alarms_feature_weather
    AlarmFeature.AWAKE_CHECK -> R.string.alarms_feature_awake_check
}

// --- Editor -----------------------------------------------------------------------------------

@StringRes
internal fun EditorSection.titleRes(): Int = when (this) {
    EditorSection.TIME -> R.string.alarms_section_time
    EditorSection.REPEAT -> R.string.alarms_section_repeat
    EditorSection.DETAILS -> R.string.alarms_section_details
    EditorSection.SOUND -> R.string.alarms_section_sound
    EditorSection.VIBRATION -> R.string.alarms_section_vibration
    EditorSection.SNOOZE -> R.string.alarms_section_snooze
    EditorSection.DISMISS -> R.string.alarms_section_dismiss
    EditorSection.MISSIONS -> R.string.alarms_section_missions
    EditorSection.HELPERS -> R.string.alarms_section_helpers
    EditorSection.AFTER_DISMISS -> R.string.alarms_section_after
    EditorSection.WATCH -> R.string.alarms_section_watch
    EditorSection.APPEARANCE -> R.string.alarms_section_look
}

@Composable
internal fun EditorSection.icon(): ImageVector = when (this) {
    EditorSection.TIME -> AppIcons.Schedule
    EditorSection.REPEAT -> AppIcons.Repeat
    EditorSection.DETAILS -> AppIcons.Label
    EditorSection.SOUND -> AppIcons.Music
    EditorSection.VIBRATION -> AppIcons.Vibration
    EditorSection.SNOOZE -> AppIcons.Snooze
    EditorSection.DISMISS -> AppIcons.AlarmOff
    EditorSection.MISSIONS -> AppIcons.Mission
    EditorSection.HELPERS -> AppIcons.Sparkle
    EditorSection.AFTER_DISMISS -> AppIcons.Coffee
    EditorSection.WATCH -> AppIcons.Watch
    EditorSection.APPEARANCE -> AppIcons.Palette
}

@StringRes
internal fun RepeatMode.labelRes(): Int = when (this) {
    RepeatMode.ONCE -> R.string.alarms_repeat_once
    RepeatMode.EVERY_DAY -> R.string.alarms_repeat_every_day
    RepeatMode.WEEKDAYS -> R.string.alarms_repeat_weekdays
    RepeatMode.WEEKENDS -> R.string.alarms_repeat_weekends
    RepeatMode.CUSTOM_DAYS -> R.string.alarms_repeat_custom
    RepeatMode.SPECIFIC_DATES -> R.string.alarms_repeat_dates
    RepeatMode.SHIFT_ROTATION -> R.string.alarms_repeat_rotation
}

@StringRes
internal fun RotationPreset.labelRes(): Int = when (this) {
    RotationPreset.FOUR_ON_TWO_OFF -> R.string.alarms_rotation_preset_4_2
    RotationPreset.TWO_ON_TWO_OFF -> R.string.alarms_rotation_preset_2_2
    RotationPreset.THREE_ON_THREE_OFF -> R.string.alarms_rotation_preset_3_3
    RotationPreset.FIVE_ON_TWO_OFF -> R.string.alarms_rotation_preset_5_2
    RotationPreset.TWO_TWO_THREE -> R.string.alarms_rotation_preset_2_2_3
}

@StringRes
internal fun VibrationPattern.labelRes(): Int = when (this) {
    VibrationPattern.BASIC -> R.string.alarms_vibration_basic
    VibrationPattern.HEARTBEAT -> R.string.alarms_vibration_heartbeat
    VibrationPattern.RAPID -> R.string.alarms_vibration_rapid
    VibrationPattern.WAVE -> R.string.alarms_vibration_wave
    VibrationPattern.SOS -> R.string.alarms_vibration_sos
    VibrationPattern.TICK_TOCK -> R.string.alarms_vibration_tick_tock
    VibrationPattern.ESCALATING -> R.string.alarms_vibration_escalating
}

@StringRes
internal fun SnoozeMode.labelRes(): Int = when (this) {
    SnoozeMode.FIXED -> R.string.alarms_snooze_fixed
    SnoozeMode.DECREASING -> R.string.alarms_snooze_decreasing
    SnoozeMode.MISSION_TO_SNOOZE -> R.string.alarms_snooze_mission
    SnoozeMode.HARDER_EACH_TIME -> R.string.alarms_snooze_harder
}

@StringRes
internal fun SnoozeMode.descriptionRes(): Int = when (this) {
    SnoozeMode.FIXED -> R.string.alarms_snooze_fixed_desc
    SnoozeMode.DECREASING -> R.string.alarms_snooze_decreasing_desc
    SnoozeMode.MISSION_TO_SNOOZE -> R.string.alarms_snooze_mission_desc
    SnoozeMode.HARDER_EACH_TIME -> R.string.alarms_snooze_harder_desc
}

@StringRes
internal fun ButtonAction.labelRes(): Int = when (this) {
    ButtonAction.NONE -> R.string.alarms_button_none
    ButtonAction.SNOOZE -> R.string.alarms_button_snooze
    ButtonAction.DISMISS -> R.string.alarms_button_dismiss
}

@StringRes
internal fun WatchRingMode.labelRes(): Int = when (this) {
    WatchRingMode.PHONE_AND_WATCH -> R.string.alarms_watch_phone_and_watch
    WatchRingMode.WATCH_ONLY -> R.string.alarms_watch_watch_only
    WatchRingMode.PHONE_ONLY -> R.string.alarms_watch_phone_only
}

@StringRes
internal fun WatchRingMode.descriptionRes(): Int = when (this) {
    WatchRingMode.PHONE_AND_WATCH -> R.string.alarms_watch_phone_and_watch_desc
    WatchRingMode.WATCH_ONLY -> R.string.alarms_watch_watch_only_desc
    WatchRingMode.PHONE_ONLY -> R.string.alarms_watch_phone_only_desc
}

@StringRes
internal fun WeatherCondition.labelRes(): Int = when (this) {
    WeatherCondition.CLEAR -> R.string.alarms_weather_clear
    WeatherCondition.PARTLY_CLOUDY -> R.string.alarms_weather_partly_cloudy
    WeatherCondition.CLOUDY -> R.string.alarms_weather_cloudy
    WeatherCondition.FOG -> R.string.alarms_weather_fog
    WeatherCondition.DRIZZLE -> R.string.alarms_weather_drizzle
    WeatherCondition.RAIN -> R.string.alarms_weather_rain
    WeatherCondition.HEAVY_RAIN -> R.string.alarms_weather_heavy_rain
    WeatherCondition.THUNDERSTORM -> R.string.alarms_weather_thunderstorm
    WeatherCondition.SNOW -> R.string.alarms_weather_snow
    WeatherCondition.UNKNOWN -> R.string.alarms_none
}

@StringRes
internal fun MissionType.labelRes(): Int = when (this) {
    MissionType.MATH -> R.string.alarms_mission_math
    MissionType.SHAKE -> R.string.alarms_mission_shake
    MissionType.BARCODE -> R.string.alarms_mission_barcode
    MissionType.PHOTO -> R.string.alarms_mission_photo
    MissionType.STEPS -> R.string.alarms_mission_steps
    MissionType.TYPING -> R.string.alarms_mission_typing
    MissionType.MEMORY -> R.string.alarms_mission_memory
    MissionType.HANDWRITING -> R.string.alarms_mission_handwriting
}

@StringRes
internal fun EditorIssue.messageRes(): Int = when (this) {
    EditorIssue.ONCE_DATE_PASSED -> R.string.alarms_issue_once_passed
    EditorIssue.NO_DAYS -> R.string.alarms_issue_no_days
    EditorIssue.NO_DATES -> R.string.alarms_issue_no_dates
    EditorIssue.DATES_PASSED -> R.string.alarms_issue_dates_passed
    EditorIssue.ROTATION_NO_ON_DAY -> R.string.alarms_issue_rotation_no_on
    EditorIssue.PLAYLIST_EMPTY -> R.string.alarms_issue_playlist_empty
    EditorIssue.SPOTIFY_INVALID -> R.string.alarms_issue_spotify_invalid
    EditorIssue.VIBRATE_ONLY_WITHOUT_VIBRATION -> R.string.alarms_issue_vibrate_only
    EditorIssue.WEATHER_NO_CONDITIONS -> R.string.alarms_issue_weather_conditions
    EditorIssue.SUNRISE_NO_OUTPUT -> R.string.alarms_issue_sunrise_no_output
    EditorIssue.SUNRISE_NO_LIGHTS -> R.string.alarms_issue_sunrise_no_lights
    EditorIssue.SNOOZE_MODE_NEEDS_MISSIONS -> R.string.alarms_issue_snooze_missions
}

@StringRes
internal fun SpotifyType.labelRes(): Int = when (this) {
    SpotifyType.TRACK -> R.string.alarms_spotify_type_track
    SpotifyType.ALBUM -> R.string.alarms_spotify_type_album
    SpotifyType.PLAYLIST -> R.string.alarms_spotify_type_playlist
    SpotifyType.ARTIST -> R.string.alarms_spotify_type_artist
    SpotifyType.SHOW -> R.string.alarms_spotify_type_show
    SpotifyType.EPISODE -> R.string.alarms_spotify_type_episode
}

@StringRes
internal fun SpotifyParseError.messageRes(): Int? = when (this) {
    SpotifyParseError.EMPTY -> null
    SpotifyParseError.SHORT_LINK -> R.string.alarms_spotify_err_short
    SpotifyParseError.UNSUPPORTED -> R.string.alarms_spotify_err_unsupported
    SpotifyParseError.INVALID -> R.string.alarms_spotify_err_invalid
}

// --- Sounds -----------------------------------------------------------------------------------

/** A bundled tone's name in the app language. */
@Composable
@ReadOnlyComposable
internal fun toneName(toneId: String): String {
    val tone = BuiltInTones.byId(toneId) ?: BuiltInTones.byId(BuiltInTones.DEFAULT_ID)!!
    return if (isThaiLocale()) tone.nameTh else tone.nameEn
}

/** What plays: tone, ringtone or file name, playlist size, Spotify title, or "Vibrate only". */
@Composable
internal fun soundName(sound: SoundConfig): String {
    if (sound.vibrateOnly) return stringResource(R.string.alarms_sound_vibrate_only)
    return when (val source = sound.source) {
        is SoundSource.BuiltIn -> toneName(source.toneId)
        is SoundSource.SystemRingtone -> source.title.ifBlank { stringResource(R.string.alarms_picker_ringtones) }
        is SoundSource.LocalFile -> source.title.ifBlank { stringResource(R.string.alarms_picker_file) }
        is SoundSource.Playlist -> rememberUiFormatters().time.localize(
            pluralStringResource(
                if (source.shuffle) R.plurals.alarms_sound_playlist_shuffled else R.plurals.alarms_sound_playlist,
                source.items.size,
                source.items.size,
            ),
        )
        is SoundSource.Spotify -> source.title.ifBlank { stringResource(R.string.alarms_spotify_title) }
    }
}

// --- Times ------------------------------------------------------------------------------------

/**
 * A ring time as "Fri 06:30" within the coming week, otherwise "4 Dec 06:30" (with the user's
 * 12/24 h clock and numerals; the year only when it is not this year).
 */
internal fun dayAndTimeLabel(formatters: UiFormatters, epochMillis: Long, zone: ZoneId, nowMillis: Long, dayTime: (String, String) -> String): String {
    val at = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(today, at.toLocalDate())
    val day = if (days in 0..6) formatters.days.short(at.dayOfWeek.value) else formatters.time.dayMonth(at.toLocalDate(), today)
    return dayTime(day, formatters.time.time(at.toLocalTime()))
}

/** [dayAndTimeLabel] with the app's "%1$s %2$s" pattern. */
@Composable
internal fun rememberDayTimeLabel(): (String, String) -> String {
    val pattern = stringResource(R.string.alarms_header_day_time)
    return { day, time -> String.format(Locale.ROOT, pattern, day, time) }
}
