package io.github.tweeter042.alarmclock.feature.integrations.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCheckbox
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherAdjustConfig
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.integrations.R
import androidx.compose.material3.rememberModalBottomSheetState
import kotlinx.coroutines.launch

/**
 * Templates of generated alarms (calendar rules, location alarms): everything about *how* an
 * alarm rings, copied from an existing alarm. Time, repeat, group, label and the features that
 * need lead time before a scheduled occurrence (smart wake, sunrise, weather adjustment) are not.
 */
internal object Templates {
    fun fromAlarm(alarm: Alarm): Alarm = alarm.copy(
        id = 0L,
        enabled = true,
        label = "",
        repeat = RepeatRule.Once(),
        groupId = null,
        skipHolidays = false,
        skippedOccurrenceAt = null,
        smartWake = SmartWakeConfig(enabled = false),
        sunrise = SunriseConfig(enabled = false),
        weatherAdjust = WeatherAdjustConfig(enabled = false),
        createdAt = 0L,
        updatedAt = 0L,
    )

    /** Same ringing behaviour (ignores the fields a template never keeps). */
    fun sameAs(a: Alarm, b: Alarm): Boolean = fromAlarm(a) == fromAlarm(b)
}

/** The sound of an alarm in a few words. */
@Composable
internal fun soundName(alarm: Alarm, formatters: UiFormatters = rememberUiFormatters()): String {
    if (alarm.sound.vibrateOnly) return stringResource(R.string.integ_template_vibrate_only)
    val thai = formatters.strings.language == AppLanguage.THAI
    return when (val source = alarm.sound.source) {
        is SoundSource.BuiltIn -> BuiltInTones.ALL.firstOrNull { it.id == source.toneId }?.let { if (thai) it.nameTh else it.nameEn }
            ?: stringResource(R.string.integ_template_ringtone)
        is SoundSource.SystemRingtone -> source.title.ifBlank { stringResource(R.string.integ_template_ringtone) }
        is SoundSource.LocalFile -> source.title.ifBlank { stringResource(R.string.integ_template_ringtone) }
        is SoundSource.Playlist -> stringResource(R.string.integ_template_playlist)
        is SoundSource.Spotify -> source.title.ifBlank { stringResource(R.string.integ_template_spotify) }
    }
}

/** "Sunrise chime · 2 missions" (the count in the user's numerals; the sound name as it is). */
@Composable
internal fun templateSummary(alarm: Alarm, formatters: UiFormatters = rememberUiFormatters()): String {
    val sound = soundName(alarm, formatters)
    val missions = alarm.missions.size
    return if (missions == 0) {
        sound
    } else {
        val count = formatters.time.localize(pluralStringResource(R.plurals.integ_template_missions, missions, missions))
        stringResource(R.string.integ_dot_join, sound, count)
    }
}

/** An alarm's name for lists: its label, else "Alarm at 7:00". */
@Composable
internal fun alarmName(alarm: Alarm, formatters: UiFormatters): String =
    alarm.label.trim().ifEmpty { stringResource(R.string.integ_template_unnamed, formatters.time.time(alarm.time)) }

/** "Copy sound & missions": the user's alarms, or the new-alarm defaults. */
@Composable
internal fun TemplatePickerSheet(
    alarms: List<Alarm>,
    onPick: (Alarm) -> Unit,
    onUseDefaults: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val formatters = rememberUiFormatters()
    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = stringResource(R.string.integ_template_picker_title)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            HelpText(stringResource(R.string.integ_template_picker_hint))
            AppListItem(
                headline = stringResource(R.string.integ_template_use_defaults),
                leadingIcon = AppIcons.Restore,
                onClick = { close(onUseDefaults) },
            )
            if (alarms.isEmpty()) {
                HelpText(stringResource(R.string.integ_template_no_alarms), Modifier.padding(vertical = AppTheme.spacing.md))
            }
            alarms.forEach { alarm ->
                AppListItem(
                    headline = alarmName(alarm, formatters),
                    supporting = templateSummary(alarm),
                    leadingIcon = AppIcons.Alarm,
                    onClick = { close { onPick(alarm) } },
                )
            }
        }
    }
}

/**
 * Multi-select of calendars. With [allOption], "All calendars" (= empty selection) is offered
 * first; [highlightHolidays] marks calendars that look like public-holiday calendars.
 */
@Composable
internal fun CalendarChooserSheet(
    title: String,
    hint: String?,
    calendars: List<CalendarInfo>,
    selected: Set<Long>,
    allOption: Boolean,
    highlightHolidays: Boolean,
    onConfirm: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var choice by remember { mutableStateOf(selected) }
    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = title) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (hint != null) HelpText(hint)
            if (calendars.isEmpty()) {
                HelpText(stringResource(R.string.integ_calendars_none), Modifier.padding(vertical = AppTheme.spacing.md))
            }
            if (allOption && calendars.isNotEmpty()) {
                CheckRow(
                    title = stringResource(R.string.integ_calendar_rule_all_calendars),
                    subtitle = null,
                    checked = choice.isEmpty(),
                    color = null,
                    badge = null,
                    onToggle = { choice = emptySet() },
                )
            }
            calendars.forEach { calendar ->
                CheckRow(
                    title = calendar.name,
                    subtitle = calendar.accountName.takeIf { it.isNotBlank() && it != calendar.name },
                    checked = calendar.id in choice,
                    color = Color(calendar.color).takeIf { calendar.color != 0 },
                    badge = if (highlightHolidays && calendar.looksLikeHolidays) stringResource(R.string.integ_calendar_badge_holidays) else null,
                    onToggle = { checked -> choice = if (checked) choice + calendar.id else choice - calendar.id },
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.md),
                horizontalArrangement = Arrangement.End,
            ) {
                AppButton(
                    text = stringResource(io.github.tweeter042.alarmclock.core.ui.R.string.ui_done),
                    onClick = { close { onConfirm(choice) } },
                    leadingIcon = AppIcons.Check,
                )
            }
        }
    }
}

@Composable
private fun CheckRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    color: Color?,
    badge: String?,
    onToggle: (Boolean) -> Unit,
) {
    val tokens = AppTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggle)
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        if (color != null) ColorDot(color)
        Column(Modifier.weight(1f)) {
            Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = tokens.colors.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = tokens.typography.bodySmall.thaiSafe(subtitle), color = tokens.colors.onSurfaceVariant, maxLines = 1)
            }
        }
        if (badge != null) Pill(badge, emphasized = true)
        AppCheckbox(checked = checked, onCheckedChange = null)
    }
}
