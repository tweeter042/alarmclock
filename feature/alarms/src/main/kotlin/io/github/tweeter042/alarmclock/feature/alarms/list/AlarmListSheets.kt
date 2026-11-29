package io.github.tweeter042.alarmclock.feature.alarms.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFilterChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIconTone
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.picker.DurationPicker
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.model.NapOptions
import io.github.tweeter042.alarmclock.feature.alarms.ui.GroupChooserSheet
import kotlinx.coroutines.launch

/** Hides the sheet with its animation, then runs [then] (which normally removes the sheet). */
@Composable
internal fun rememberSheetCloser(sheetState: SheetState, onDismiss: () -> Unit): (then: () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    return { then ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }
}

/**
 * The actions of one alarm: skip the next ring (or undo the skip), duplicate, test ring and
 * delete. The title repeats the alarm's time and label so it is clear which alarm this is.
 *
 * @param nextOccurrence the ring "Skip next" would skip (null if nothing to skip).
 */
@Composable
internal fun AlarmActionsSheet(
    alarm: Alarm,
    nextOccurrence: Long?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onSkip: () -> Unit,
    onUnskip: () -> Unit,
    onDuplicate: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState, onDismiss)
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = alarmActionsTitle(alarm)) {
        AlarmActionsContent(
            alarm = alarm,
            nextOccurrence = nextOccurrence,
            onEdit = { close(onEdit) },
            onSkip = { close(onSkip) },
            onUnskip = { close(onUnskip) },
            onDuplicate = { close(onDuplicate) },
            onTest = { close(onTest) },
            onDelete = { close(onDelete) },
        )
    }
}

/** "06:30 · Wake up": which alarm the actions are for. */
@Composable
internal fun alarmActionsTitle(alarm: Alarm): String {
    val time = rememberUiFormatters().time.time(alarm.time)
    return if (alarm.label.isBlank()) time else "$time · ${alarm.label}"
}

/** The rows of [AlarmActionsSheet] (also rendered on their own in screenshot tests). */
@Composable
internal fun AlarmActionsContent(
    alarm: Alarm,
    nextOccurrence: Long?,
    onEdit: () -> Unit,
    onSkip: () -> Unit,
    onUnskip: () -> Unit,
    onDuplicate: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val nowMillis = rememberNow(60_000L)
    val skippedAt = AlarmListLogic.pendingSkip(alarm, nowMillis)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        AppListItem(headline = stringResource(R.string.alarms_actions_edit), leadingIcon = AppIcons.Edit, onClick = onEdit)
        when {
            skippedAt != null -> AppListItem(
                headline = stringResource(R.string.alarms_actions_unskip),
                supporting = stringResource(R.string.alarms_actions_unskip_detail, ringTimeLabel(skippedAt, nowMillis)),
                leadingIcon = AppIcons.Undo,
                onClick = onUnskip,
            )
            AlarmListLogic.canSkip(alarm) && nextOccurrence != null -> AppListItem(
                headline = stringResource(R.string.alarms_actions_skip),
                supporting = stringResource(R.string.alarms_actions_skip_detail, ringTimeLabel(nextOccurrence, nowMillis)),
                leadingIcon = AppIcons.AlarmOff,
                onClick = onSkip,
            )
        }
        AppListItem(headline = stringResource(R.string.alarms_actions_duplicate), leadingIcon = AppIcons.Copy, onClick = onDuplicate)
        AppListItem(
            headline = stringResource(R.string.alarms_actions_test),
            supporting = stringResource(R.string.alarms_actions_test_detail),
            leadingIcon = AppIcons.Play,
            onClick = onTest,
        )
        // The snackbar offers Undo right after deleting.
        AppListItem(
            headline = stringResource(R.string.alarms_actions_delete),
            leadingIcon = AppIcons.Delete,
            leadingIconTone = LeadingIconTone.Danger,
            onClick = onDelete,
        )
    }
}

/** "Take a nap": quick lengths, or a custom length on wheels, and when it would ring. */
@Composable
internal fun NapSheet(onDismiss: () -> Unit, onStart: (minutes: Int) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState, onDismiss)
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = stringResource(R.string.alarms_nap_title)) {
        NapContent(onStart = { minutes -> close { onStart(minutes) } })
    }
}

/** The body of [NapSheet] (also rendered on its own in screenshot tests). */
@Composable
internal fun NapContent(onStart: (minutes: Int) -> Unit, initialCustom: Boolean = false) {
    var minutes by rememberSaveable { mutableIntStateOf(NapOptions.PRESETS[2]) }
    var custom by rememberSaveable { mutableStateOf(initialCustom) }
    var customMillis by rememberSaveable { mutableLongStateOf(NapOptions.DEFAULT_CUSTOM_MINUTES * 60_000L) }
    val chosen = if (custom) NapOptions.minutesOf(customMillis) else minutes
    val formatters = rememberUiFormatters()
    val zone = rememberZone()
    val nowMillis = rememberNow(1_000L)
    val spacing = AppTheme.spacing
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(stringResource(R.string.alarms_nap_body), style = AppTheme.typography.bodyMedium, color = AppTheme.colors.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            NapOptions.PRESETS.forEach { preset ->
                AppFilterChip(
                    text = formatters.duration.duration(preset * 60_000L),
                    selected = !custom && minutes == preset,
                    onClick = {
                        minutes = preset
                        custom = false
                    },
                )
            }
            AppFilterChip(
                text = stringResource(R.string.alarms_nap_custom),
                selected = custom,
                onClick = { custom = true },
                leadingIcon = AppIcons.Tune,
            )
        }
        if (custom) {
            DurationPicker(
                durationMillis = customMillis,
                onDurationChange = { customMillis = it.coerceAtMost(NapOptions.MAX_MINUTES * 60_000L) },
                showSeconds = false,
                maxHours = NapOptions.MAX_MINUTES / 60,
            )
        }
        val valid = NapOptions.isValid(chosen)
        Text(
            text = if (valid) {
                stringResource(R.string.alarms_nap_rings_at, formatters.time.time(NapOptions.ringsAt(nowMillis, chosen), zone))
            } else {
                stringResource(R.string.alarms_nap_invalid)
            },
            style = AppTheme.typography.titleMedium,
            color = if (valid) AppTheme.colors.onSurface else AppTheme.colors.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        AppButton(
            text = stringResource(R.string.alarms_nap_start),
            onClick = { onStart(chosen) },
            enabled = valid,
            size = AppButtonSize.Large,
            leadingIcon = AppIcons.Nap,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The screen menu: turn all alarms on or off, select alarms, manage groups. */
@Composable
internal fun AlarmListMenuSheet(
    onDismiss: () -> Unit,
    onEnableAll: () -> Unit,
    onDisableAll: () -> Unit,
    onSelect: () -> Unit,
    onGroups: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState, onDismiss)
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = stringResource(R.string.alarms_menu_title)) {
        AlarmListMenuContent(
            onEnableAll = { close(onEnableAll) },
            onDisableAll = { close(onDisableAll) },
            onSelect = { close(onSelect) },
            onGroups = { close(onGroups) },
        )
    }
}

/** The rows of [AlarmListMenuSheet] (also rendered on their own in screenshot tests). */
@Composable
internal fun AlarmListMenuContent(onEnableAll: () -> Unit, onDisableAll: () -> Unit, onSelect: () -> Unit, onGroups: () -> Unit) {
    Column {
        AppListItem(stringResource(R.string.alarms_menu_enable_all), leadingIcon = AppIcons.AlarmOn, onClick = onEnableAll)
        AppListItem(stringResource(R.string.alarms_menu_disable_all), leadingIcon = AppIcons.AlarmOff, onClick = onDisableAll)
        AppListItem(stringResource(R.string.alarms_menu_select), leadingIcon = AppIcons.Checklist, onClick = onSelect)
        AppListItem(stringResource(R.string.alarms_menu_groups), leadingIcon = AppIcons.Folder, onClick = onGroups)
    }
}

/** Picks a group for the selected alarms (or none), or creates a new one and moves them there. */
@Composable
internal fun MoveToGroupSheet(
    groups: List<AlarmGroup>,
    alarmCounts: Map<Long, Int>,
    onDismiss: () -> Unit,
    onMove: (AlarmGroup?) -> Unit,
    onCreate: (String) -> Unit,
) {
    GroupChooserSheet(
        title = stringResource(R.string.alarms_move_title),
        groups = groups,
        alarmCounts = alarmCounts,
        selectedId = null,
        showSelection = false,
        noneLabel = stringResource(R.string.alarms_move_none),
        newGroupLabel = stringResource(R.string.alarms_move_new),
        createLabel = stringResource(R.string.alarms_move_create),
        onDismiss = onDismiss,
        onPick = onMove,
        onCreate = onCreate,
    )
}
