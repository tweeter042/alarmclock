package io.github.tweeter042.alarmclock.feature.settings.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppConfirmDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.service.BackupSummary
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.Choice
import io.github.tweeter042.alarmclock.feature.settings.ui.ChoiceSheet
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.HelpText
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe
import io.github.tweeter042.alarmclock.feature.settings.ui.toneColor
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

data class BackupActions(
    val onBack: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onAutoBackup: (Boolean) -> Unit = {},
    /** Opens the folder picker; [enableAfter] = turn automatic backup on once a folder is chosen. */
    val onChooseFolder: (enableAfter: Boolean) -> Unit = {},
    val onInterval: (Int) -> Unit = {},
    val onBackUpNow: () -> Unit = {},
)

/** "6 alarms, 2 groups and 3 timers". */
@Composable
internal fun summaryText(summary: BackupSummary, f: UiFormatters): String {
    val parts = BackupLogic.counts(summary).map { (kind, count) ->
        val res = when (kind) {
            BackupCountKind.ALARMS -> R.plurals.settings_backup_count_alarms
            BackupCountKind.GROUPS -> R.plurals.settings_backup_count_groups
            BackupCountKind.TIMERS -> R.plurals.settings_backup_count_timers
            BackupCountKind.WORLD_CLOCKS -> R.plurals.settings_backup_count_world_clocks
            BackupCountKind.HOLIDAYS -> R.plurals.settings_backup_count_holidays
            BackupCountKind.OTHER -> R.plurals.settings_backup_count_other
        }
        pluralStringResource(res, count, f.time.number(count))
    }
    return when (parts.size) {
        0 -> stringResource(R.string.settings_backup_count_settings_only)
        1 -> parts.first()
        else -> stringResource(R.string.settings_backup_count_join, parts.dropLast(1).joinToString(stringResource(R.string.settings_list_separator)), parts.last())
    }
}

@Composable
internal fun intervalLabel(days: Int, f: UiFormatters): String =
    if (days == 1) stringResource(R.string.settings_backup_interval_daily) else pluralStringResource(R.plurals.settings_backup_interval_days, days, f.time.number(days))

/** Settings › Backup & restore. */
@Composable
internal fun BackupScreen(state: BackupUiState, actions: BackupActions, snackbarHostState: SnackbarHostState? = null) {
    var intervalSheet by rememberSaveable { mutableStateOf(false) }
    val f = rememberUiFormatters()
    val backup = state.backup
    SettingsScaffold(
        title = stringResource(R.string.settings_backup_title),
        onBack = actions.onBack,
        snackbarHostState = snackbarHostState,
        testTag = SettingsTestTags.BACKUP,
    ) {
        item(key = "file") {
            BackupCard(
                title = stringResource(R.string.settings_backup_export_title),
                body = stringResource(R.string.settings_backup_export_body),
                icon = AppIcons.Backup,
                busy = state.running == BackupOperation.EXPORT,
            ) {
                AppButton(text = stringResource(R.string.settings_backup_export), onClick = actions.onExport, enabled = !state.busy, size = AppButtonSize.Small, leadingIcon = AppIcons.Share)
            }
        }
        item(key = "restore") {
            BackupCard(
                title = stringResource(R.string.settings_backup_import_title),
                body = stringResource(R.string.settings_backup_import_body),
                icon = AppIcons.Restore,
                busy = state.running == BackupOperation.IMPORT,
            ) {
                AppButton(
                    text = stringResource(R.string.settings_backup_import),
                    onClick = actions.onImport,
                    enabled = !state.busy,
                    variant = AppButtonVariant.Secondary,
                    size = AppButtonSize.Small,
                    leadingIcon = AppIcons.Folder,
                )
            }
        }
        item(key = "auto") {
            SettingsGroup(title = stringResource(R.string.settings_backup_auto_title), footer = stringResource(R.string.settings_backup_auto_footer)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_backup_auto),
                    summary = stringResource(if (state.hasFolder) R.string.settings_backup_auto_summary else R.string.settings_backup_auto_summary_no_folder),
                    checked = backup.autoBackupEnabled && state.hasFolder,
                    onCheckedChange = { on -> if (on && !state.hasFolder) actions.onChooseFolder(true) else actions.onAutoBackup(on) },
                    icon = AppIcons.Schedule,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_backup_folder),
                    value = when {
                        !state.hasFolder -> stringResource(R.string.settings_backup_folder_none)
                        else -> state.folderName ?: stringResource(R.string.settings_backup_folder_unnamed)
                    },
                    onClick = { actions.onChooseFolder(false) },
                    icon = AppIcons.Folder,
                )
                if (state.hasFolder && !state.folderWritable) {
                    HelpText(stringResource(R.string.settings_backup_folder_lost), color = toneColor(StatusTone.ERROR, 4.5f))
                }
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_backup_interval),
                    value = intervalLabel(BackupLogic.coerceInterval(backup.intervalDays), f),
                    onClick = { intervalSheet = true },
                    icon = AppIcons.Repeat,
                    enabled = state.hasFolder,
                )
                GroupDivider()
                LastBackupRow(backup.lastBackupAt, f)
                if (state.running == BackupOperation.BACK_UP_NOW) {
                    AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm), horizontalArrangement = Arrangement.End) {
                    AppButton(
                        text = stringResource(R.string.settings_backup_now),
                        onClick = actions.onBackUpNow,
                        enabled = state.hasFolder && !state.busy,
                        variant = AppButtonVariant.Tonal,
                        size = AppButtonSize.Small,
                        leadingIcon = AppIcons.Backup,
                    )
                }
            }
        }
    }
    if (intervalSheet) {
        ChoiceSheet(
            title = stringResource(R.string.settings_backup_interval),
            choices = BackupLogic.INTERVAL_OPTIONS.map { Choice(it, intervalLabel(it, f)) },
            selected = BackupLogic.coerceInterval(backup.intervalDays),
            onSelect = actions.onInterval,
            onDismiss = { intervalSheet = false },
        )
    }
}

@Composable
private fun LastBackupRow(lastBackupAt: Long?, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val now = rememberNow(60_000L)
    val zone = rememberZone()
    val text = if (lastBackupAt == null) {
        stringResource(R.string.settings_backup_last_never)
    } else {
        stringResource(R.string.settings_backup_last, f.time.dayAndTime(lastBackupAt, zone, now))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md), verticalAlignment = Alignment.CenterVertically) {
        LeadingIcon(AppIcons.History)
        Spacer(Modifier.width(tokens.spacing.lg))
        Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = tokens.colors.onSurfaceVariant)
    }
}

@Composable
private fun BackupCard(title: String, body: String, icon: androidx.compose.ui.graphics.vector.ImageVector, busy: Boolean, action: @Composable () -> Unit) {
    val tokens = AppTheme.tokens
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            LeadingIcon(icon)
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
                Text(body, style = tokens.typography.bodyMedium.thaiSafe(body), color = LocalContentColor.current.copy(alpha = 0.85f))
            }
        }
        if (busy) AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth().padding(top = tokens.spacing.md))
        Row(Modifier.fillMaxWidth().padding(top = tokens.spacing.md), horizontalArrangement = Arrangement.End) { action() }
    }
}

/** How to restore: add to the current data (merge) or replace everything. */
@Composable
internal fun ImportModeDialog(onChoose: (replace: Boolean) -> Unit, onDismiss: () -> Unit) {
    var replace by rememberSaveable { mutableStateOf(false) }
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    if (confirmReplace) {
        AppConfirmDialog(
            title = stringResource(R.string.settings_backup_replace_confirm_title),
            message = stringResource(R.string.settings_backup_replace_confirm_message),
            confirmLabel = stringResource(R.string.settings_backup_replace_confirm_action),
            onConfirm = { onChoose(true) },
            onDismiss = { confirmReplace = false },
            destructive = true,
            icon = AppIcons.Warning,
        )
        return
    }
    AppDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.settings_backup_mode_title),
        icon = AppIcons.Restore,
        confirmButton = {
            AppButton(
                text = stringResource(R.string.settings_backup_mode_restore),
                onClick = { if (replace) confirmReplace = true else onChoose(false) },
                size = AppButtonSize.Small,
            )
        },
        dismissButton = {
            AppButton(text = stringResource(DsR.string.ds_cancel), onClick = onDismiss, variant = AppButtonVariant.Text, size = AppButtonSize.Small)
        },
    ) {
        Column(Modifier.selectableGroup()) {
            ModeOption(stringResource(R.string.settings_backup_mode_merge), stringResource(R.string.settings_backup_mode_merge_desc), selected = !replace) { replace = false }
            ModeOption(stringResource(R.string.settings_backup_mode_replace), stringResource(R.string.settings_backup_mode_replace_desc), selected = replace) { replace = true }
        }
    }
}

@Composable
private fun ModeOption(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    val tokens = AppTheme.tokens
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = tokens.spacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        AppRadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(tokens.spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = tokens.colors.onSurface)
            Text(description, style = tokens.typography.bodyMedium.thaiSafe(description), color = tokens.colors.onSurfaceVariant)
        }
    }
}

/** The result of an operation that needs more than a snackbar (restore summary, failures). */
@Composable
internal fun BackupResultDialog(result: BackupResult, onDismiss: () -> Unit) {
    val f = rememberUiFormatters()
    when (result) {
        is BackupResult.Imported -> AppDialog(
            onDismissRequest = onDismiss,
            title = stringResource(R.string.settings_backup_restored_title),
            text = stringResource(
                if (result.replaced) R.string.settings_backup_restored_replaced else R.string.settings_backup_restored_merged,
                summaryText(result.summary, f),
                result.summary.appVersion,
            ),
            icon = AppIcons.CheckCircle,
            confirmButton = { AppButton(text = stringResource(R.string.settings_done), onClick = onDismiss, size = AppButtonSize.Small) },
        )
        is BackupResult.Failed -> AppDialog(
            onDismissRequest = onDismiss,
            title = stringResource(
                when (result.operation) {
                    BackupOperation.EXPORT -> R.string.settings_backup_failed_export
                    BackupOperation.IMPORT -> R.string.settings_backup_failed_import
                    BackupOperation.BACK_UP_NOW -> R.string.settings_backup_failed_now
                    BackupOperation.CHOOSE_FOLDER -> R.string.settings_backup_failed_folder
                },
            ),
            text = result.messageRes?.let { stringResource(it) } ?: stringResource(R.string.settings_backup_failed_generic),
            icon = AppIcons.Error,
            confirmButton = { AppButton(text = stringResource(DsR.string.ds_ok), onClick = onDismiss, size = AppButtonSize.Small) },
        )
        else -> Unit
    }
}
