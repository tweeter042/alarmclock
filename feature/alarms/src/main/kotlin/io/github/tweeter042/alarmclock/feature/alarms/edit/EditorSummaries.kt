package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.preview.localizedName
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.ui.labelRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.soundName
import java.time.ZonedDateTime

/** Minutes as "5 min" / "1 h" in the user's language and numerals. */
internal fun UiFormatters.minutes(minutes: Int): String = duration.duration(minutes * 60_000L)

/** Seconds as "30 s" / "1 min 30 s". */
internal fun UiFormatters.seconds(seconds: Int): String = duration.durationWithSeconds(seconds * 1_000L)

/**
 * The one-line summary a collapsed section shows (the current values, One UI style), e.g.
 * "Sunrise chime · 80% · fades in over 30 s".
 */
@Composable
internal fun sectionSummary(section: EditorSection, state: EditorUiState.Ready, now: ZonedDateTime): String? {
    val alarm = state.alarm
    val f = rememberUiFormatters()
    val separator = " · "
    val none = stringResource(R.string.alarms_none)
    return when (section) {
        EditorSection.TIME -> null
        EditorSection.REPEAT -> f.repeat.summary(alarm.repeat, alarm.time, now)
        EditorSection.DETAILS -> listOfNotNull(
            alarm.label.trim().ifBlank { null },
            state.group?.name ?: stringResource(R.string.alarms_group_none),
        ).joinToString(separator)
        EditorSection.SOUND -> soundSummary(alarm, f)
        EditorSection.VIBRATION -> if (alarm.vibration.enabled) stringResource(alarm.vibration.pattern.labelRes()) else stringResource(R.string.alarms_off)
        EditorSection.SNOOZE -> if (!alarm.snooze.enabled) {
            stringResource(R.string.alarms_off)
        } else {
            val count = if (alarm.snooze.maxCount <= 0) {
                stringResource(R.string.alarms_snooze_unlimited)
            } else {
                f.time.localize(pluralStringResource(R.plurals.alarms_snooze_up_to, alarm.snooze.maxCount, alarm.snooze.maxCount))
            }
            stringResource(R.string.alarms_snooze_summary, f.minutes(alarm.snooze.durationMinutes), count)
        }
        EditorSection.DISMISS -> stringResource(
            if (alarm.dismiss.autoAction == AutoAction.SNOOZE) R.string.alarms_dismiss_summary_snooze else R.string.alarms_dismiss_summary_stop,
            f.minutes(alarm.dismiss.ringDurationMinutes),
        )
        EditorSection.MISSIONS -> if (alarm.missions.isEmpty()) {
            none
        } else {
            alarm.missions.map { stringResource(it.type.labelRes()) }.joinToString(separator)
        }
        EditorSection.HELPERS -> buildList {
            if (alarm.awakeCheck.enabled) add(stringResource(R.string.alarms_feature_awake_check))
            if (alarm.smartWake.enabled) add(stringResource(R.string.alarms_smart_wake))
            if (alarm.sunrise.enabled) add(stringResource(R.string.alarms_sunrise))
            if (alarm.briefing.enabled) add(stringResource(R.string.alarms_briefing))
            if (alarm.weatherAdjust.enabled) add(stringResource(R.string.alarms_weather))
            if (alarm.smartHome.onRingSceneId != null || alarm.smartHome.onDismissSceneId != null) add(stringResource(R.string.alarms_scenes))
        }.ifEmpty { listOf(none) }.joinToString(separator)
        EditorSection.AFTER_DISMISS -> buildList {
            alarm.afterDismiss.openApp?.let { add(stringResource(R.string.alarms_after_opens, it.label)) }
            if (alarm.afterDismiss.showMorningRoutine) add(stringResource(R.string.alarms_after_routine_short))
            if (alarm.afterDismiss.showBriefingCard) add(stringResource(R.string.alarms_after_card_short))
        }.ifEmpty { listOf(none) }.joinToString(separator)
        EditorSection.WATCH -> stringResource(alarm.watch.mode.labelRes())
        EditorSection.APPEARANCE -> {
            val themeId = alarm.appearance.themeId
            if (themeId == null) {
                stringResource(R.string.alarms_look_same_as_app)
            } else {
                val palette = ThemeCatalog.palette(themeId, alarm.appearance.paletteId)
                "${ThemeCatalog.theme(themeId).localizedName()}$separator${palette.localizedName()}"
            }
        }
    }
}

@Composable
private fun soundSummary(alarm: Alarm, f: UiFormatters): String {
    val sound = alarm.sound
    val name = soundName(sound)
    if (sound.vibrateOnly) return name
    val volume = stringResource(R.string.alarms_percent, f.time.number(sound.volumePercent))
    return if (sound.fadeInSeconds > 0) {
        stringResource(R.string.alarms_sound_summary_fade, name, volume, f.seconds(sound.fadeInSeconds))
    } else {
        stringResource(R.string.alarms_sound_summary, name, volume)
    }
}
