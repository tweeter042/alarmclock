package io.github.tweeter042.alarmclock.feature.alarms.model

import io.github.tweeter042.alarmclock.core.model.alarm.AfterDismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AwakeCheckConfig
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingConfig
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingAppearance
import io.github.tweeter042.alarmclock.core.model.alarm.SmartHomeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import java.time.LocalDate
import java.time.LocalDateTime

/** Everything the user can do in the alarm editor. Handled by [EditorReducer]. */
sealed interface EditorAction {
    data class SetTime(val hour: Int, val minute: Int) : EditorAction

    /** [now] decides defaults such as the first date of a date list. */
    data class SelectRepeatMode(val mode: RepeatMode, val now: LocalDateTime) : EditorAction
    data class SetWeekDays(val days: Set<Int>) : EditorAction
    data class SetOnceDate(val date: LocalDate?) : EditorAction
    data class AddDate(val date: LocalDate) : EditorAction
    data class RemoveDate(val date: LocalDate) : EditorAction
    data class ApplyRotationPreset(val preset: RotationPreset) : EditorAction
    data class ToggleRotationDay(val index: Int) : EditorAction
    data class SetRotationLength(val length: Int) : EditorAction
    data class SetRotationAnchor(val date: LocalDate) : EditorAction

    data class SetLabel(val label: String) : EditorAction
    data class SetGroup(val groupId: Long?) : EditorAction
    data class SetSkipHolidays(val skip: Boolean) : EditorAction

    /** Whether a one-time alarm deletes itself once it has rung (`Alarm.deleteAfterDismiss`). */
    data class SetDeleteAfterDismiss(val delete: Boolean) : EditorAction

    data class UpdateSound(val sound: SoundConfig) : EditorAction
    data class UpdateVibration(val vibration: VibrationConfig) : EditorAction
    data class UpdateSnooze(val snooze: SnoozeConfig) : EditorAction
    data class UpdateDismiss(val dismiss: DismissConfig) : EditorAction
    data class SetMissions(val missions: List<MissionConfig>) : EditorAction
    data class UpdateAwakeCheck(val awakeCheck: AwakeCheckConfig) : EditorAction
    data class UpdateSmartWake(val smartWake: SmartWakeConfig) : EditorAction
    data class UpdateSunrise(val sunrise: SunriseConfig) : EditorAction
    data class UpdateBriefing(val briefing: BriefingConfig) : EditorAction
    data class UpdateWeatherAdjust(val weatherAdjust: WeatherAdjustConfig) : EditorAction
    data class UpdateSmartHome(val smartHome: SmartHomeConfig) : EditorAction
    data class UpdateAfterDismiss(val afterDismiss: AfterDismissConfig) : EditorAction
    data class UpdateWatch(val watch: WatchConfig) : EditorAction
    data class UpdateAppearance(val appearance: RingAppearance) : EditorAction

    data class ToggleSection(val section: EditorSection) : EditorAction

    /** After a blocked save: open the sections that hold the problems. */
    data class RevealIssues(val sections: Set<EditorSection>) : EditorAction
}

/**
 * The editor's state machine: `(state, action) → state`, pure and unit tested.
 *
 * Besides applying edits it keeps the draft consistent:
 * - every value is kept in its allowed range ([AlarmRules.normalize]);
 * - changing the time or the repeat rule forgets a "skip next" (it pointed at an occurrence of the
 *   old schedule);
 * - leaving a repeat mode remembers its input, so coming back restores it;
 * - choosing "vibrate only" switches vibration on (a silent, motionless alarm is impossible);
 * - nothing but [EditorAction.SetDeleteAfterDismiss] touches `deleteAfterDismiss`, so an alarm set
 *   to delete itself after use (e.g. by the assistant) keeps doing so through every other edit.
 */
object EditorReducer {

    fun reduce(state: EditorState, action: EditorAction): EditorState = when (action) {
        is EditorAction.SetTime -> {
            if (action.hour !in 0..23 || action.minute !in 0..59) {
                state
            } else {
                state.editSchedule { it.copy(time = AlarmTime(action.hour, action.minute)) }
            }
        }
        is EditorAction.SelectRepeatMode -> selectMode(state, action.mode, action.now)
        is EditorAction.SetWeekDays -> {
            val days = action.days.filter { it in 1..7 }.toSet()
            val mode = if (state.repeatMode == RepeatMode.CUSTOM_DAYS) RepeatMode.CUSTOM_DAYS else RepeatPresets.weeklyModeOf(days)
            state.copy(repeatMode = mode).editSchedule { it.copy(repeat = RepeatRule.Weekly(days)) }
        }
        is EditorAction.SetOnceDate -> state.copy(repeatMode = RepeatMode.ONCE).editSchedule { it.copy(repeat = RepeatRule.Once(action.date)) }
        is EditorAction.AddDate -> {
            val dates = (state.alarm.repeat as? RepeatRule.SpecificDates)?.dates.orEmpty()
            state.copy(repeatMode = RepeatMode.SPECIFIC_DATES)
                .editSchedule { it.copy(repeat = RepeatRule.SpecificDates(RepeatPresets.addDate(dates, action.date))) }
        }
        is EditorAction.RemoveDate -> {
            val rule = state.alarm.repeat as? RepeatRule.SpecificDates
            if (rule == null) state else state.editSchedule { it.copy(repeat = RepeatRule.SpecificDates(RepeatPresets.removeDate(rule.dates, action.date))) }
        }
        is EditorAction.ApplyRotationPreset -> editRotation(state) { it.copy(pattern = action.preset.pattern) }
        is EditorAction.ToggleRotationDay -> editRotation(state) { it.copy(pattern = RotationPatterns.toggle(it.pattern, action.index)) }
        is EditorAction.SetRotationLength -> editRotation(state) { it.copy(pattern = RotationPatterns.resize(it.pattern, action.length)) }
        is EditorAction.SetRotationAnchor -> editRotation(state) { it.copy(anchorDate = action.date) }

        is EditorAction.SetLabel -> state.edit { it.copy(label = action.label.take(AlarmRules.LABEL_MAX_LENGTH)) }
        is EditorAction.SetGroup -> state.edit { it.copy(groupId = action.groupId?.takeIf { id -> id > 0 }) }
        is EditorAction.SetSkipHolidays -> state.edit { it.copy(skipHolidays = action.skip) }
        is EditorAction.SetDeleteAfterDismiss -> state.edit { it.copy(deleteAfterDismiss = action.delete) }

        is EditorAction.UpdateSound -> state.edit { alarm ->
            val sound = AlarmRules.normalize(action.sound)
            val vibration = if (sound.vibrateOnly && !alarm.sound.vibrateOnly) alarm.vibration.copy(enabled = true) else alarm.vibration
            alarm.copy(sound = sound, vibration = vibration)
        }
        is EditorAction.UpdateVibration -> state.edit { it.copy(vibration = action.vibration) }
        is EditorAction.UpdateSnooze -> state.edit { it.copy(snooze = AlarmRules.normalize(action.snooze)) }
        is EditorAction.UpdateDismiss -> state.edit { it.copy(dismiss = AlarmRules.normalize(action.dismiss)) }
        is EditorAction.SetMissions -> state.edit { it.copy(missions = action.missions) }
        is EditorAction.UpdateAwakeCheck -> state.edit { it.copy(awakeCheck = AlarmRules.normalize(action.awakeCheck)) }
        is EditorAction.UpdateSmartWake -> state.edit { it.copy(smartWake = AlarmRules.normalize(action.smartWake)) }
        is EditorAction.UpdateSunrise -> state.edit { it.copy(sunrise = AlarmRules.normalize(action.sunrise)) }
        is EditorAction.UpdateBriefing -> state.edit { it.copy(briefing = AlarmRules.normalize(action.briefing)) }
        is EditorAction.UpdateWeatherAdjust -> state.edit { it.copy(weatherAdjust = AlarmRules.normalize(action.weatherAdjust)) }
        is EditorAction.UpdateSmartHome -> state.edit { it.copy(smartHome = action.smartHome) }
        is EditorAction.UpdateAfterDismiss -> state.edit { it.copy(afterDismiss = action.afterDismiss) }
        is EditorAction.UpdateWatch -> state.edit { it.copy(watch = action.watch) }
        is EditorAction.UpdateAppearance -> state.edit { alarm ->
            // A palette belongs to a theme: following the app theme also follows its palette.
            val appearance = if (action.appearance.themeId == null) action.appearance.copy(paletteId = null) else action.appearance
            alarm.copy(appearance = appearance)
        }

        is EditorAction.ToggleSection -> {
            if (action.section == EditorSection.TIME) {
                state
            } else {
                val expanded = if (action.section in state.expanded) state.expanded - action.section else state.expanded + action.section
                state.copy(expanded = expanded)
            }
        }
        is EditorAction.RevealIssues -> state.copy(expanded = state.expanded + action.sections)
    }

    private fun selectMode(state: EditorState, mode: RepeatMode, now: LocalDateTime): EditorState {
        if (mode == state.repeatMode) return state
        val memory = RepeatPresets.remember(state.memory, state.repeatMode, state.alarm.repeat)
        val rule = RepeatPresets.ruleFor(mode, state.alarm.repeat, memory, state.alarm.time, now)
        return state.copy(repeatMode = mode, memory = memory).editSchedule { it.copy(repeat = rule) }
    }

    private fun editRotation(state: EditorState, transform: (RepeatRule.Rotation) -> RepeatRule.Rotation): EditorState {
        val rule = state.alarm.repeat as? RepeatRule.Rotation ?: return state
        return state.editSchedule { it.copy(repeat = transform(rule)) }
    }

    private inline fun EditorState.edit(transform: (Alarm) -> Alarm): EditorState = copy(alarm = transform(alarm))

    /** An edit of the time or the repeat rule: a pending "skip next" no longer applies. */
    private inline fun EditorState.editSchedule(transform: (Alarm) -> Alarm): EditorState {
        val edited = transform(alarm)
        val changed = edited.time != alarm.time || edited.repeat != alarm.repeat
        return copy(alarm = if (changed) edited.copy(skippedOccurrenceAt = null) else edited)
    }
}
