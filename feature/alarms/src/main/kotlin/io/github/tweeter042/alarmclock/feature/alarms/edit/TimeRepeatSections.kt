package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFilterChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.DayOfWeekSelector
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.alarm.AlarmScheduleCalculator
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.picker.TimeWheelPicker
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmRules
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorAction
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.model.RepeatMode
import io.github.tweeter042.alarmclock.feature.alarms.model.RotationPatterns
import io.github.tweeter042.alarmclock.feature.alarms.model.RotationPreset
import io.github.tweeter042.alarmclock.feature.alarms.ui.dayAndTimeLabel
import io.github.tweeter042.alarmclock.feature.alarms.ui.labelRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.rememberDayTimeLabel
import io.github.tweeter042.alarmclock.feature.alarms.ui.TextWithAction
import io.github.tweeter042.alarmclock.feature.alarms.ui.thaiSafe
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Section 1: the time in the theme's clock face, the wheels to set it, and a live "Rings in
 * 7 h 23 min (Fri 06:30)" (or why the alarm will not ring).
 */
@Composable
internal fun TimeSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    onTypeTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alarm = state.alarm
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val dayTime = rememberDayTimeLabel()
    val next = remember(alarm, state.groupEnabled, state.holidays, now) {
        AlarmScheduleCalculator.nextOccurrence(
            alarm = alarm.copy(enabled = true),
            after = now,
            isHoliday = { it in state.holidays },
            groupEnabled = state.groupEnabled,
        )
    }
    val ringsIn = when {
        !state.groupEnabled -> stringResource(R.string.alarms_time_group_off, state.group?.name.orEmpty())
        next == null -> stringResource(R.string.alarms_time_no_ring)
        else -> {
            val at = next.toInstant().toEpochMilli()
            val nowMillis = now.toInstant().toEpochMilli()
            stringResource(
                R.string.alarms_time_rings_in,
                formatters.duration.until(at - nowMillis),
                dayAndTimeLabel(formatters, at, now.zone, nowMillis, dayTime),
            )
        }
    }
    AppCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = tokens.spacing.lg, horizontal = tokens.spacing.md)) {
        ClockDisplay(
            time = LocalTime.of(alarm.time.hour, alarm.time.minute),
            use24h = formatters.time.use24h,
            numerals = region.numerals,
            size = ClockSize.Large,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.size(tokens.spacing.md))
        TimeWheelPicker(
            hour = alarm.time.hour,
            minute = alarm.time.minute,
            onTimeChange = { h, m -> onAction(EditorAction.SetTime(h, m)) },
        )
        Spacer(Modifier.size(tokens.spacing.sm))
        val ok = next != null && state.groupEnabled
        val skippedAt = alarm.skippedOccurrenceAt?.takeIf { it > now.toInstant().toEpochMilli() }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = if (ok) AppIcons.Alarm else AppIcons.AlarmOff,
                contentDescription = null,
                tint = if (ok) tokens.colors.onSurfaceVariant else tokens.colors.error,
                modifier = Modifier.padding(start = tokens.spacing.sm).size(20.dp),
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = tokens.spacing.sm)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    text = ringsIn,
                    style = tokens.typography.bodyMedium.thaiSafe(ringsIn),
                    color = if (ok) tokens.colors.onSurface else tokens.colors.error,
                )
                if (skippedAt != null) {
                    val skipping = stringResource(
                        R.string.alarms_time_skipping,
                        dayAndTimeLabel(formatters, skippedAt, now.zone, now.toInstant().toEpochMilli(), dayTime),
                    )
                    Text(skipping, style = tokens.typography.bodySmall.thaiSafe(skipping), color = tokens.colors.onSurfaceVariant)
                }
            }
            AppIconButton(
                icon = AppIcons.Keyboard,
                contentDescription = stringResource(R.string.alarms_time_type),
                onClick = onTypeTime,
            )
        }
        if (AlarmRules.deletesAfterUse(alarm)) {
            DeletesAfterUseRow(onKeep = { onAction(EditorAction.SetDeleteAfterDismiss(false)) })
        }
    }
}

/**
 * For a one-time alarm that deletes itself once it has rung (set by another app, e.g. the
 * assistant): says so, and keeps the alarm instead (saved with the other edits).
 */
@Composable
private fun DeletesAfterUseRow(onKeep: () -> Unit) {
    val tokens = AppTheme.tokens
    val text = stringResource(R.string.alarms_time_deletes_itself)
    TextWithAction(
        gap = tokens.spacing.sm,
        modifier = Modifier.fillMaxWidth().testTag(AlarmsTestTags.EDITOR_DELETES_ITSELF),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Delete,
                    contentDescription = null,
                    tint = tokens.colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = tokens.spacing.sm).size(20.dp),
                )
                Text(
                    text = text,
                    style = tokens.typography.bodyMedium.thaiSafe(text),
                    color = tokens.colors.onSurface,
                    modifier = Modifier.padding(start = tokens.spacing.sm),
                )
            }
        },
        action = {
            AppButton(
                text = stringResource(R.string.alarms_time_keep),
                onClick = onKeep,
                variant = AppButtonVariant.Text,
                size = AppButtonSize.Small,
            )
        },
    )
}

/** Which date the repeat section asks for. */
internal enum class DateTarget { ONCE, ADD, ANCHOR }

/** Section 2: once (optionally on a date), weekdays, specific dates or a shift rotation. */
@Composable
internal fun RepeatSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    onPickDate: (DateTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val alarm = editor.alarm
    val spacing = AppTheme.spacing
    val formatters = rememberUiFormatters()
    val region = LocalRegionSettings.current
    EditorSectionCard(
        section = EditorSection.REPEAT,
        summary = sectionSummary(EditorSection.REPEAT, state, now),
        expanded = editor.isExpanded(EditorSection.REPEAT),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.REPEAT)) },
        issues = state.issuesIn(EditorSection.REPEAT),
        modifier = modifier,
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            RepeatMode.entries.forEach { mode ->
                AppFilterChip(
                    text = stringResource(mode.labelRes()),
                    selected = editor.repeatMode == mode,
                    onClick = { onAction(EditorAction.SelectRepeatMode(mode, now.toLocalDateTime())) },
                )
            }
        }
        when (val rule = alarm.repeat) {
            is RepeatRule.Once -> {
                val today = now.toLocalDate()
                val nextTimeLabel = if (alarm.time.toLocalTime().isAfter(now.toLocalTime())) formatters.time.relativeDay(today, today) else formatters.time.relativeDay(today.plusDays(1), today)
                SettingsValueRow(
                    title = stringResource(R.string.alarms_repeat_once_date),
                    value = rule.date?.let { formatters.time.dateLong(it) } ?: stringResource(R.string.alarms_repeat_once_next, nextTimeLabel),
                    onClick = { onPickDate(DateTarget.ONCE) },
                    icon = AppIcons.Calendar,
                )
                if (rule.date != null) {
                    AppButton(
                        text = stringResource(R.string.alarms_repeat_once_clear),
                        onClick = { onAction(EditorAction.SetOnceDate(null)) },
                        variant = AppButtonVariant.Text,
                        size = AppButtonSize.Small,
                        leadingIcon = AppIcons.Close,
                        modifier = Modifier.padding(start = spacing.sm),
                    )
                }
            }
            is RepeatRule.Weekly -> {
                DayOfWeekSelector(
                    selectedDays = rule.days,
                    onSelectedDaysChange = { onAction(EditorAction.SetWeekDays(it)) },
                    firstDayOfWeek = region.firstDayOfWeek,
                    modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm),
                )
                HelpText(stringResource(R.string.alarms_repeat_days_hint))
            }
            is RepeatRule.SpecificDates -> {
                val today = now.toLocalDate()
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    rule.dates.forEach { date ->
                        val label = formatters.time.dateShort(date, today)
                        val remove = stringResource(R.string.alarms_repeat_dates_remove, label)
                        AppChip(
                            text = label,
                            onClick = { onAction(EditorAction.RemoveDate(date)) },
                            leadingIcon = AppIcons.Close,
                            modifier = Modifier.semantics { contentDescription = remove },
                        )
                    }
                }
                AppButton(
                    text = stringResource(R.string.alarms_repeat_dates_add),
                    onClick = { onPickDate(DateTarget.ADD) },
                    variant = AppButtonVariant.Secondary,
                    leadingIcon = AppIcons.Add,
                    modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs),
                )
                HelpText(stringResource(R.string.alarms_repeat_dates_hint))
            }
            is RepeatRule.Rotation -> RotationEditor(state, rule, now, onAction, onPickDate)
        }
    }
}

@Composable
private fun RotationEditor(
    state: EditorUiState.Ready,
    rule: RepeatRule.Rotation,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    onPickDate: (DateTarget) -> Unit,
) {
    val spacing = AppTheme.spacing
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val dayTime = rememberDayTimeLabel()
    val alarm = state.alarm

    FieldLabel(stringResource(R.string.alarms_rotation_presets))
    val current = RotationPreset.of(rule.pattern)
    ChipChoice(
        options = RotationPreset.entries,
        selected = { it == current },
        label = { stringResource(it.labelRes()) },
        onSelect = { onAction(EditorAction.ApplyRotationPreset(it)) },
    )

    // Cycle length stepper.
    Row(
        Modifier.fillMaxWidth().padding(start = spacing.lg, end = spacing.sm, top = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.alarms_rotation_length),
            style = tokens.typography.titleSmall,
            color = tokens.colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        AppIconButton(
            icon = AppIcons.Remove,
            contentDescription = stringResource(R.string.alarms_rotation_shorter),
            onClick = { onAction(EditorAction.SetRotationLength(rule.pattern.size - 1)) },
            enabled = rule.pattern.size > RotationPatterns.MIN_LENGTH,
        )
        Text(
            text = formatters.time.localize(pluralStringResource(R.plurals.alarms_rotation_days, rule.pattern.size, rule.pattern.size)),
            style = tokens.typography.titleMedium,
            color = tokens.colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 72.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        AppIconButton(
            icon = AppIcons.Add,
            contentDescription = stringResource(R.string.alarms_rotation_longer),
            onClick = { onAction(EditorAction.SetRotationLength(rule.pattern.size + 1)) },
            enabled = rule.pattern.size < RotationPatterns.MAX_LENGTH,
        )
    }

    FieldLabel(stringResource(R.string.alarms_rotation_pattern))
    Column(Modifier.padding(horizontal = spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        rule.pattern.chunked(DAYS_PER_ROW).forEachIndexed { row, days ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs), modifier = Modifier.fillMaxWidth()) {
                days.forEachIndexed { column, on ->
                    val index = row * DAYS_PER_ROW + column
                    RotationDay(
                        number = formatters.time.number(index + 1),
                        on = on,
                        description = stringResource(R.string.alarms_rotation_day, index + 1),
                        stateText = stringResource(if (on) R.string.alarms_rotation_work else R.string.alarms_rotation_off),
                        onToggle = { onAction(EditorAction.ToggleRotationDay(index)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(DAYS_PER_ROW - days.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    HelpText(stringResource(R.string.alarms_rotation_pattern_hint))

    SettingsValueRow(
        title = stringResource(R.string.alarms_rotation_anchor),
        value = formatters.time.dateLong(rule.anchorDate),
        onClick = { onPickDate(DateTarget.ANCHOR) },
        icon = AppIcons.Today,
    )

    FieldLabel(stringResource(R.string.alarms_rotation_next))
    val upcoming = remember(rule, alarm.time, alarm.skipHolidays, state.holidays, now) {
        RotationPatterns.upcoming(rule, alarm.time, now, count = 5, skipHolidays = alarm.skipHolidays, isHoliday = { it in state.holidays })
    }
    if (upcoming.isEmpty()) {
        HelpText(stringResource(R.string.alarms_rotation_next_none))
    } else {
        val nowMillis = now.toInstant().toEpochMilli()
        Column(Modifier.padding(horizontal = spacing.lg), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            upcoming.forEach { at ->
                val millis = at.toInstant().toEpochMilli()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Alarm, contentDescription = null, tint = tokens.colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(spacing.sm))
                    Text(
                        text = dayTime(formatters.time.dateShort(at.toLocalDate(), now.toLocalDate()), formatters.time.time(at.toLocalTime())),
                        style = tokens.typography.bodyMedium,
                        color = tokens.colors.onSurface,
                    )
                    Spacer(Modifier.width(spacing.sm))
                    Text(
                        text = formatters.duration.until(millis - nowMillis),
                        style = tokens.typography.bodySmall,
                        color = tokens.colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun RotationDay(
    number: String,
    on: Boolean,
    description: String,
    stateText: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val outlined = tokens.border.outlineFilledControls
    Box(
        modifier
            .heightIn(min = 44.dp)
            .aspectRatio(1f, matchHeightConstraintsFirst = false)
            .themedContainer(
                shape = tokens.shapes.dayToggle,
                fill = if (on) SolidColor(c.primary) else null,
                border = when {
                    outlined -> ContainerBorder(tokens.border.width, tokens.border.color)
                    on -> null
                    else -> ContainerBorder(1.dp, c.outline)
                },
                shadow = ShadowSpec.None,
            )
            .toggleable(value = on, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics {
                contentDescription = description
                stateDescription = stateText
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = number,
            style = tokens.typography.labelLarge,
            color = if (on) c.onPrimary else c.onSurface,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

private const val DAYS_PER_ROW = 7
