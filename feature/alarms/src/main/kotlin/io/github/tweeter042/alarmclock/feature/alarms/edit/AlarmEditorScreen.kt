package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.ui.component.ConfirmDialog
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.picker.DatePickerSheet
import io.github.tweeter042.alarmclock.core.ui.picker.TimeInputMode
import io.github.tweeter042.alarmclock.core.ui.picker.TimePickerSheet
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorAction
import io.github.tweeter042.alarmclock.feature.alarms.model.RepeatPresets
import io.github.tweeter042.alarmclock.feature.alarms.sound.SoundPickerSheet
import io.github.tweeter042.alarmclock.feature.alarms.ui.ButtonPair
import io.github.tweeter042.alarmclock.feature.alarms.ui.GroupChooserSheet
import io.github.tweeter042.alarmclock.feature.alarms.vibration.rememberVibrationPreviewer
import java.time.Instant

/** Callbacks of [AlarmEditorScreen] (navigation and the ViewModel's commands). */
@Immutable
internal class EditorCallbacks(
    /** Leaves the editor without asking (changes are discarded). */
    val onExit: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onPreview: () -> Unit = {},
    /** Deletes the alarm (already confirmed by the user). */
    val onDelete: () -> Unit = {},
    val onCreateGroup: (String) -> Unit = {},
    val onManageHolidays: () -> Unit = {},
    val onOpenWatchSetup: () -> Unit = {},
    val onOpenSmartThingsSetup: () -> Unit = {},
    val onManageMissionAssets: () -> Unit = {},
    val onTryMission: (MissionConfig) -> Unit = {},
    /** Opens the handwriting models screen (the S Pen mission's "Manage"); null: not offered. */
    val onManageHandwriting: (() -> Unit)? = null,
)

/**
 * The alarm editor: twelve themed, collapsible sections (time, repeat, name and group, sound,
 * vibration, snooze, ringing and dismissing, missions, wake-up helpers, after dismiss, Galaxy
 * Watch, ring screen look), with Preview and a large Save in the reachable bottom bar. Back with
 * unsaved changes asks before discarding them, and so does the app opening another screen from a
 * notification, widget or shortcut ([leaveRequested]; the choice goes to [onLeaveAnswer]: true =
 * discard and open it, false = keep editing).
 */
@Composable
internal fun AlarmEditorScreen(
    state: EditorUiState.Ready,
    onAction: (EditorAction) -> Unit,
    callbacks: EditorCallbacks,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    leaveRequested: Boolean = false,
    onLeaveAnswer: (discard: Boolean) -> Unit = {},
) {
    val editor = state.editor
    val alarm = editor.alarm
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var showSound by rememberSaveable { mutableStateOf(false) }
    var showGroups by rememberSaveable { mutableStateOf(false) }
    var dateTarget by rememberSaveable { mutableStateOf<DateTarget?>(null) }
    var typeTime by rememberSaveable { mutableStateOf(false) }
    val vibration = rememberVibrationPreviewer()
    val zone = rememberZone()
    val now = Instant.ofEpochMilli(rememberNow(MINUTE)).atZone(zone)
    val formatters = rememberUiFormatters()

    val requestBack: () -> Unit = {
        vibration.stop()
        if (editor.isDirty) confirmDiscard = true else callbacks.onExit()
    }
    BackHandler(onBack = requestBack)

    AppScaffold(
        title = stringResource(if (editor.isNew) R.string.alarms_editor_new else R.string.alarms_editor_edit),
        modifier = modifier.testTag(AlarmsTestTags.EDITOR),
        navigationIcon = { AppBackButton(onClick = requestBack) },
        actions = {
            if (!editor.isNew) {
                AppIconButton(AppIcons.Delete, stringResource(R.string.alarms_editor_delete), onClick = { confirmDelete = true })
            }
        },
        bottomBar = {
            EditorBottomBar(
                busy = state.busy,
                onPreview = {
                    vibration.stop()
                    callbacks.onPreview()
                },
                onSave = {
                    vibration.stop()
                    callbacks.onSave()
                },
            )
        },
        snackbarHostState = snackbarHostState,
    ) { padding ->
        val spacing = AppTheme.spacing
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = spacing.screen,
                end = spacing.screen,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.gutter),
            modifier = Modifier.fillMaxSize().testTag(AlarmsTestTags.EDITOR_LIST),
        ) {
            item(key = "time") { TimeSection(state, now, onAction, onTypeTime = { typeTime = true }) }
            item(key = "repeat") { RepeatSection(state, now, onAction, onPickDate = { dateTarget = it }) }
            item(key = "details") {
                DetailsSection(state, now, onAction, onPickGroup = { showGroups = true }, onManageHolidays = callbacks.onManageHolidays)
            }
            item(key = "sound") { SoundSection(state, now, onAction, onPickSound = { showSound = true }) }
            item(key = "vibration") { VibrationSection(state, now, onAction, vibration) }
            item(key = "snooze") { SnoozeSection(state, now, onAction) }
            item(key = "dismiss") { DismissSection(state, now, onAction) }
            item(key = "missions") {
                MissionsSection(
                    state, now, onAction,
                    onManageAssets = callbacks.onManageMissionAssets,
                    onTryMission = callbacks.onTryMission,
                    onManageHandwriting = callbacks.onManageHandwriting,
                )
            }
            item(key = "helpers") {
                HelpersSection(state, now, onAction, HelperLinks(callbacks.onOpenWatchSetup, callbacks.onOpenSmartThingsSetup))
            }
            item(key = "after") { AfterDismissSection(state, now, onAction) }
            item(key = "watch") { WatchSection(state, now, onAction) }
            item(key = "look") { AppearanceSection(state, now, onAction) }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.alarms_editor_delete_title),
            message = stringResource(R.string.alarms_editor_delete_message, formatters.time.time(editor.original.time)),
            confirmLabel = stringResource(R.string.alarms_actions_delete),
            onConfirm = callbacks.onDelete,
            onDismiss = { confirmDelete = false },
            destructive = true,
            icon = AppIcons.Delete,
        )
    }
    if (confirmDiscard || leaveRequested) {
        // ConfirmDialog calls onDismiss right after onConfirm: answer a leave request only once.
        var answered by remember(leaveRequested) { mutableStateOf(false) }
        ConfirmDialog(
            title = stringResource(R.string.alarms_editor_discard_title),
            message = stringResource(R.string.alarms_editor_discard_message),
            confirmLabel = stringResource(R.string.alarms_editor_discard),
            onConfirm = {
                answered = true
                vibration.stop()
                if (leaveRequested) onLeaveAnswer(true) else callbacks.onExit()
            },
            onDismiss = {
                confirmDiscard = false
                if (leaveRequested && !answered) {
                    answered = true
                    onLeaveAnswer(false)
                }
            },
            dismissLabel = stringResource(R.string.alarms_editor_keep),
            destructive = true,
        )
    }
    if (showSound) {
        SoundPickerSheet(
            sound = alarm.sound,
            onSoundChange = { onAction(EditorAction.UpdateSound(it)) },
            onDismiss = { showSound = false },
        )
    }
    if (showGroups) {
        GroupChooserSheet(
            title = stringResource(R.string.alarms_group_pick_title),
            groups = state.groups,
            alarmCounts = null,
            selectedId = alarm.groupId,
            showSelection = true,
            noneLabel = stringResource(R.string.alarms_group_none),
            newGroupLabel = stringResource(R.string.alarms_group_new),
            createLabel = stringResource(R.string.alarms_group_create),
            onDismiss = { showGroups = false },
            onPick = { onAction(EditorAction.SetGroup(it?.id)) },
            onCreate = callbacks.onCreateGroup,
        )
    }
    dateTarget?.let { target ->
        val today = now.toLocalDate()
        val rule = alarm.repeat
        val initial = when (target) {
            DateTarget.ONCE -> (rule as? RepeatRule.Once)?.date ?: RepeatPresets.nextRingDate(alarm.time, now.toLocalDateTime())
            DateTarget.ADD -> (rule as? RepeatRule.SpecificDates)?.dates?.maxOrNull()?.plusDays(1)?.takeIf { !it.isBefore(today) }
                ?: RepeatPresets.nextRingDate(alarm.time, now.toLocalDateTime())
            DateTarget.ANCHOR -> (rule as? RepeatRule.Rotation)?.anchorDate ?: today
        }
        DatePickerSheet(
            initialDate = initial,
            onConfirm = { date ->
                dateTarget = null
                when (target) {
                    DateTarget.ONCE -> onAction(EditorAction.SetOnceDate(date))
                    DateTarget.ADD -> onAction(EditorAction.AddDate(date))
                    DateTarget.ANCHOR -> onAction(EditorAction.SetRotationAnchor(date))
                }
            },
            onDismiss = { dateTarget = null },
            title = stringResource(
                when (target) {
                    DateTarget.ONCE -> R.string.alarms_repeat_once_date
                    DateTarget.ADD -> R.string.alarms_repeat_dates_add
                    DateTarget.ANCHOR -> R.string.alarms_rotation_anchor
                },
            ),
            minDate = if (target == DateTarget.ANCHOR) null else today,
        )
    }
    if (typeTime) {
        TimePickerSheet(
            initialTime = alarm.time,
            onConfirm = { time ->
                typeTime = false
                onAction(EditorAction.SetTime(time.hour, time.minute))
            },
            onDismiss = { typeTime = false },
            initialMode = TimeInputMode.Keyboard,
        )
    }
}

@Composable
private fun EditorBottomBar(busy: Boolean, onPreview: () -> Unit, onSave: () -> Unit) {
    val tokens = AppTheme.tokens
    Column(
        Modifier
            .fillMaxWidth()
            .background(tokens.colors.bar)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
    ) {
        AppDivider()
        // Side by side (Save wider, on the thumb side); stacked when large text needs the room.
        Box(Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md)) {
            ButtonPair(
                gap = tokens.spacing.md,
                secondWeight = SAVE_WEIGHT,
                first = {
                    AppButton(
                        text = stringResource(R.string.alarms_editor_preview),
                        onClick = onPreview,
                        variant = AppButtonVariant.Secondary,
                        size = AppButtonSize.Large,
                        leadingIcon = AppIcons.Play,
                        enabled = !busy,
                    )
                },
                second = {
                    AppButton(
                        text = stringResource(R.string.alarms_editor_save),
                        onClick = onSave,
                        size = AppButtonSize.Large,
                        leadingIcon = AppIcons.Check,
                        enabled = !busy,
                    )
                },
            )
        }
    }
}

/** The editor's frame while loading, or when the alarm no longer exists. */
@Composable
internal fun EditorPlaceholder(isNew: Boolean, notFound: Boolean, onBack: () -> Unit) {
    AppScaffold(
        title = stringResource(if (isNew) R.string.alarms_editor_new else R.string.alarms_editor_edit),
        navigationIcon = { AppBackButton(onClick = onBack) },
        modifier = Modifier.testTag(AlarmsTestTags.EDITOR),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (notFound) {
                EmptyState(
                    icon = AppIcons.AlarmOff,
                    title = stringResource(R.string.alarms_editor_not_found_title),
                    body = stringResource(R.string.alarms_editor_not_found_body),
                    actionLabel = stringResource(R.string.alarms_editor_back),
                    onAction = onBack,
                )
            } else {
                LoadingState()
            }
        }
    }
}

private const val MINUTE = 60_000L

/** Save is this many times as wide as Preview when both fit on one line. */
private const val SAVE_WEIGHT = 1.4f
