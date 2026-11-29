package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import java.time.LocalDateTime

enum class IssueSeverity {
    /** The alarm cannot be saved like this. */
    ERROR,

    /** Saved as is, but probably not what the user wants. */
    WARNING,
}

/** A problem with the draft, shown in [section]. */
enum class EditorIssue(val severity: IssueSeverity, val section: EditorSection) {
    /** "Once" on a date whose time has already passed. */
    ONCE_DATE_PASSED(IssueSeverity.ERROR, EditorSection.REPEAT),

    /** "Custom days" without any day. */
    NO_DAYS(IssueSeverity.ERROR, EditorSection.REPEAT),

    /** "Specific dates" without any date. */
    NO_DATES(IssueSeverity.ERROR, EditorSection.REPEAT),

    /** Every listed date (at the alarm's time) is in the past. */
    DATES_PASSED(IssueSeverity.ERROR, EditorSection.REPEAT),

    /** A shift rotation in which the alarm never rings. */
    ROTATION_NO_ON_DAY(IssueSeverity.ERROR, EditorSection.REPEAT),

    /** A playlist without songs. */
    PLAYLIST_EMPTY(IssueSeverity.ERROR, EditorSection.SOUND),

    /** A Spotify source whose URI is not a valid Spotify URI. */
    SPOTIFY_INVALID(IssueSeverity.ERROR, EditorSection.SOUND),

    /** "Vibrate only" while vibration is off: the alarm would be silent and still. */
    VIBRATE_ONLY_WITHOUT_VIBRATION(IssueSeverity.ERROR, EditorSection.VIBRATION),

    /** Weather adjustment on, but no weather condition chosen. */
    WEATHER_NO_CONDITIONS(IssueSeverity.ERROR, EditorSection.HELPERS),

    /** Sunrise on, but neither the screen nor any light is used. */
    SUNRISE_NO_OUTPUT(IssueSeverity.ERROR, EditorSection.HELPERS),

    /** Sunrise uses lights (and the screen), but no light is chosen. */
    SUNRISE_NO_LIGHTS(IssueSeverity.WARNING, EditorSection.HELPERS),

    /** A snooze mode that works through missions, but the alarm has none. */
    SNOOZE_MODE_NEEDS_MISSIONS(IssueSeverity.WARNING, EditorSection.SNOOZE),
}

/** Checks a draft before saving (pure; unit tested). */
object EditorValidation {

    fun validate(alarm: Alarm, mode: RepeatMode, now: LocalDateTime): List<EditorIssue> = buildList {
        val time = alarm.time.toLocalTime()
        when (val rule = alarm.repeat) {
            is RepeatRule.Once -> rule.date?.let { date -> if (!date.atTime(time).isAfter(now)) add(EditorIssue.ONCE_DATE_PASSED) }
            is RepeatRule.Weekly -> if (rule.days.none { it in 1..7 } && mode == RepeatMode.CUSTOM_DAYS) add(EditorIssue.NO_DAYS)
            is RepeatRule.SpecificDates -> when {
                rule.dates.isEmpty() -> add(EditorIssue.NO_DATES)
                rule.dates.none { it.atTime(time).isAfter(now) } -> add(EditorIssue.DATES_PASSED)
            }
            is RepeatRule.Rotation -> if (rule.pattern.none { it }) add(EditorIssue.ROTATION_NO_ON_DAY)
        }
        if (!alarm.sound.vibrateOnly) {
            when (val source = alarm.sound.source) {
                is SoundSource.Playlist -> if (source.items.isEmpty()) add(EditorIssue.PLAYLIST_EMPTY)
                is SoundSource.Spotify -> if (!SpotifyLinks.isValidUri(source.uri)) add(EditorIssue.SPOTIFY_INVALID)
                else -> Unit
            }
        }
        if (alarm.sound.vibrateOnly && !alarm.vibration.enabled) add(EditorIssue.VIBRATE_ONLY_WITHOUT_VIBRATION)
        if (alarm.weatherAdjust.enabled && alarm.weatherAdjust.conditions.isEmpty()) add(EditorIssue.WEATHER_NO_CONDITIONS)
        if (alarm.sunrise.enabled) {
            val lights = alarm.sunrise.useLights && alarm.sunrise.lightDeviceIds.isNotEmpty()
            when {
                !alarm.sunrise.useScreen && !lights -> add(EditorIssue.SUNRISE_NO_OUTPUT)
                alarm.sunrise.useLights && alarm.sunrise.lightDeviceIds.isEmpty() -> add(EditorIssue.SUNRISE_NO_LIGHTS)
            }
        }
        val missionSnooze = alarm.snooze.mode == SnoozeMode.MISSION_TO_SNOOZE || alarm.snooze.mode == SnoozeMode.HARDER_EACH_TIME
        if (alarm.snooze.enabled && missionSnooze && alarm.missions.isEmpty()) add(EditorIssue.SNOOZE_MODE_NEEDS_MISSIONS)
    }

    fun errors(issues: List<EditorIssue>): List<EditorIssue> = issues.filter { it.severity == IssueSeverity.ERROR }

    fun canSave(issues: List<EditorIssue>): Boolean = errors(issues).isEmpty()
}
