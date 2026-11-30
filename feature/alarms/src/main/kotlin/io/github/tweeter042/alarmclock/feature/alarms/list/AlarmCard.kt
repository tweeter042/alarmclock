package io.github.tweeter042.alarmclock.feature.alarms.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockDisplay
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCheckbox
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.ui.dayAndTimeLabel
import io.github.tweeter042.alarmclock.feature.alarms.ui.icon
import io.github.tweeter042.alarmclock.feature.alarms.ui.labelRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.rememberDayTimeLabel
import io.github.tweeter042.alarmclock.feature.alarms.ui.thaiSafe
import java.time.Instant
import java.time.LocalTime

/**
 * One alarm in the list: the time in the theme's clock face, label, repeat summary, small
 * indicators (missions, smart wake, sunrise, watch, holidays, briefing, …), a "Skips next" badge
 * and the on/off switch. In multi-select mode the switch becomes a checkbox.
 *
 * TalkBack reads the row as one item with the essentials: label, time, repeat, indicators and
 * badges, then its state — on or off, and when it rings next ([nextRingAt], null when it won't;
 * [snoozed]: that is the end of its snooze). In multi-select the state starts with "Selected" or
 * "Not selected", and a double tap is announced as "Select" or "Deselect". The S Pen hover card
 * adds the details for pointer users only.
 */
@Composable
internal fun AlarmCard(
    alarm: Alarm,
    groupOffName: String?,
    selectionMode: Boolean,
    selected: Boolean,
    nowMillis: Long,
    nextRingAt: Long?,
    snoozed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onMore: () -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formatters = rememberUiFormatters()
    val region = LocalRegionSettings.current
    val zone = rememberZone()
    val dayTime = rememberDayTimeLabel()
    val timeText = formatters.time.time(alarm.time)
    val repeat = formatters.repeat.summary(alarm.repeat, alarm.time, Instant.ofEpochMilli(nowMillis).atZone(zone))
    val skippedAt = AlarmListLogic.pendingSkip(alarm, nowMillis)
    val active = alarm.enabled && groupOffName == null
    val features = AlarmListLogic.features(alarm)

    val alarmState = when {
        !alarm.enabled -> stringResource(R.string.alarms_off)
        groupOffName != null -> stringResource(R.string.alarms_card_state_group_off)
        // A snooze ends within the hour: its time is enough.
        nextRingAt != null && snoozed -> stringResource(R.string.alarms_card_state_snoozed, formatters.time.time(nextRingAt, zone))
        nextRingAt != null -> stringResource(R.string.alarms_card_state_next, formatters.time.dayAndTime(nextRingAt, zone, nowMillis))
        else -> stringResource(R.string.alarms_card_state_no_ring)
    }
    // A custom state description replaces the "selected / not selected" TalkBack would say for
    // `selected`, so in multi-select the selection leads the row's state.
    val state = if (selectionMode) {
        stringResource(if (selected) R.string.alarms_card_state_selected else R.string.alarms_card_state_not_selected, alarmState)
    } else {
        alarmState
    }

    val editLabel = stringResource(R.string.alarms_card_edit)
    val selectLabel = stringResource(R.string.alarms_card_select)
    val deselectLabel = stringResource(R.string.alarms_card_deselect)
    val deleteLabel = stringResource(R.string.alarms_actions_delete)
    val duplicateLabel = stringResource(R.string.alarms_actions_duplicate)

    AppCard(
        onClick = onClick,
        onLongClick = onLongClick,
        onClickLabel = when {
            !selectionMode -> editLabel
            selected -> deselectLabel
            else -> selectLabel
        },
        variant = if (selected) AppCardVariant.Emphasis else AppCardVariant.Default,
        contentPadding = PaddingValues(start = AppTheme.spacing.lg, end = AppTheme.spacing.xs, top = AppTheme.spacing.md, bottom = AppTheme.spacing.md),
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                stateDescription = state
                if (selectionMode) {
                    this.selected = selected
                } else {
                    customActions = listOf(
                        CustomAccessibilityAction(selectLabel) { onLongClick(); true },
                        CustomAccessibilityAction(duplicateLabel) { onDuplicate(); true },
                        CustomAccessibilityAction(deleteLabel) { onDelete(); true },
                    )
                }
            },
    ) {
        val secondary = if (selected) LocalContentColor.current.copy(alpha = 0.82f) else AppTheme.colors.onSurfaceVariant
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .weight(1f)
                    .alpha(if (active) 1f else INACTIVE_ALPHA),
                // Room between the label, the clock (flip cards, LCD panels) and the repeat line.
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            ) {
                if (alarm.label.isNotBlank()) {
                    Text(
                        text = alarm.label,
                        style = AppTheme.typography.titleSmall.thaiSafe(alarm.label),
                        color = LocalContentColor.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ClockDisplay(
                    time = LocalTime.of(alarm.time.hour, alarm.time.minute),
                    use24h = formatters.time.use24h,
                    numerals = region.numerals,
                    size = ClockSize.Compact,
                )
                // The repeat summary, followed by the small indicators (they wrap under a long summary).
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = repeat,
                        style = AppTheme.typography.bodyMedium,
                        color = secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    features.forEach { feature ->
                        Icon(
                            imageVector = feature.icon(),
                            contentDescription = stringResource(feature.labelRes()),
                            tint = secondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (skippedAt != null || groupOffName != null) {
                    Spacer(Modifier.height(AppTheme.spacing.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                    ) {
                        if (skippedAt != null) {
                            InfoBadge(stringResource(R.string.alarms_card_skips_next, dayAndTimeLabel(formatters, skippedAt, zone, nowMillis, dayTime)))
                        }
                        if (groupOffName != null) {
                            InfoBadge(stringResource(R.string.alarms_card_group_off, groupOffName))
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (selectionMode) {
                    // Decorative: the row's state says whether it is selected (a text-style
                    // checkbox, "[x]", would otherwise be read out as part of the row).
                    Box(Modifier.size(56.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                        AppCheckbox(checked = selected, onCheckedChange = null)
                    }
                } else {
                    AppSwitch(
                        checked = alarm.enabled,
                        onCheckedChange = onToggle,
                        modifier = Modifier
                            .padding(end = AppTheme.spacing.sm)
                            .semantics { contentDescription = timeText },
                    )
                    AppIconButton(
                        icon = AppIcons.More,
                        contentDescription = stringResource(R.string.alarms_card_more, timeText),
                        onClick = onMore,
                    )
                }
            }
        }
    }
}

/** A small pill under the repeat summary ("Skips next: Mon 06:30", "Group Work is off"). */
@Composable
private fun InfoBadge(text: String) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    // Large text may wrap the badge (the ring time must stay readable): a wrapped badge takes the
    // theme's field shape, as a pill around several lines would squeeze them.
    var wrapped by remember(text) { mutableStateOf(false) }
    Row(
        Modifier
            .themedContainer(
                shape = if (wrapped) tokens.shapes.field else tokens.shapes.chip,
                fill = SolidColor(c.secondary),
                border = if (tokens.border.outlineFilledControls) ContainerBorder(1.5.dp, tokens.border.color) else null,
                shadow = ShadowSpec.None,
            )
            .padding(horizontal = AppTheme.spacing.sm, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.AlarmOff, contentDescription = null, tint = c.onSecondary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = AppTheme.typography.labelMedium.thaiSafe(text),
            color = c.onSecondary,
            maxLines = BADGE_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { wrapped = it.lineCount > 1 },
        )
    }
}

private const val BADGE_MAX_LINES = 3

/** Swipe left or right to delete, with the theme's danger colour behind the card. */
@Composable
internal fun SwipeToDelete(
    enabled: Boolean,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        gesturesEnabled = enabled,
        onDismiss = { value -> if (value != SwipeToDismissBoxValue.Settled) onDelete() },
        backgroundContent = {
            val direction = state.dismissDirection
            if (direction != SwipeToDismissBoxValue.Settled) {
                val tokens = AppTheme.tokens
                Box(
                    Modifier
                        .fillMaxSize()
                        .themedContainer(tokens.shapes.card, SolidColor(tokens.colors.error), null, ShadowSpec.None)
                        .padding(horizontal = AppTheme.spacing.xl),
                    contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Delete, contentDescription = null, tint = tokens.colors.onError)
                        Spacer(Modifier.width(AppTheme.spacing.sm))
                        Text(stringResource(R.string.alarms_swipe_delete), style = AppTheme.typography.labelLarge, color = tokens.colors.onError)
                    }
                }
            } else {
                Spacer(Modifier.fillMaxSize())
            }
        },
    ) { content() }
}

private const val INACTIVE_ALPHA = 0.5f
