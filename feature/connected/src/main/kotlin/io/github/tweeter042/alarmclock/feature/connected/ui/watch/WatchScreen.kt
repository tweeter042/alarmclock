package io.github.tweeter042.alarmclock.feature.connected.ui.watch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCheckbox
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.ui.common.BodyText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ButtonRow
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ConnectedScaffold
import io.github.tweeter042.alarmclock.feature.connected.ui.common.CopyLine
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Group
import io.github.tweeter042.alarmclock.feature.connected.ui.common.GroupDivider
import io.github.tweeter042.alarmclock.feature.connected.ui.common.HelpText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.InfoCard
import io.github.tweeter042.alarmclock.feature.connected.ui.common.StatusHeader
import io.github.tweeter042.alarmclock.feature.connected.ui.common.StatusTone
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Steps

internal class WatchActions(
    val onRefresh: () -> Unit = {},
    val onSyncNow: () -> Unit = {},
    val onSetSync: (Boolean) -> Unit = {},
    val onSetThemeFollows: (Boolean) -> Unit = {},
    val onSetDefaultMode: (WatchRingMode, Boolean) -> Unit = { _, _ -> },
    val onTestVibration: () -> Unit = {},
)

internal object WatchTags {
    const val LIST = "conn_watch_list"
}

/** The watch APK name used in the install commands. */
internal const val WEAR_APK = "alarmclock-wear.apk"

@Composable
internal fun WatchScreen(
    state: WatchUiState,
    actions: WatchActions,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState? = null,
) {
    var modeSheet by rememberSaveable { mutableStateOf(false) }
    ConnectedScaffold(
        title = stringResource(R.string.conn_watch_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        testTag = WatchTags.LIST,
    ) {
        item(key = "intro") {
            InfoCard(
                title = stringResource(R.string.conn_watch_intro_title),
                body = stringResource(R.string.conn_watch_intro_body),
                icon = AppIcons.Watch,
            )
        }
        item(key = "status") { WatchStatusGroup(state, actions) }
        item(key = "settings") {
            Group(title = stringResource(R.string.conn_watch_section_settings)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.conn_watch_sync),
                    summary = stringResource(R.string.conn_watch_sync_summary),
                    checked = state.settings.syncEnabled,
                    onCheckedChange = actions.onSetSync,
                    icon = AppIcons.Refresh,
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.conn_watch_theme),
                    summary = stringResource(R.string.conn_watch_theme_summary),
                    checked = state.settings.themeFollowsPhone,
                    onCheckedChange = actions.onSetThemeFollows,
                    icon = AppIcons.Palette,
                    enabled = state.settings.syncEnabled,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.conn_watch_default_mode),
                    value = stringResource(modeLabel(state.settings.defaultMode)),
                    onClick = { modeSheet = true },
                    icon = AppIcons.Vibration,
                )
            }
        }
        item(key = "test") {
            Group(title = stringResource(R.string.conn_watch_section_test)) {
                BodyText(stringResource(R.string.conn_watch_test_body))
                ButtonRow {
                    AppButton(
                        text = stringResource(if (state.testing) R.string.conn_watch_testing else R.string.conn_watch_test),
                        onClick = actions.onTestVibration,
                        variant = AppButtonVariant.Tonal,
                        enabled = !state.testing && state.settings.syncEnabled,
                        leadingIcon = AppIcons.Vibration,
                    )
                }
            }
        }
        item(key = "install") { InstallGroup() }
    }
    if (modeSheet) {
        AppBottomSheet(onDismissRequest = { modeSheet = false }, title = stringResource(R.string.conn_watch_default_mode)) {
            RingModeSheetContent(
                initial = state.settings.defaultMode,
                onSave = { mode, applyAll ->
                    modeSheet = false
                    actions.onSetDefaultMode(mode, applyAll)
                },
            )
        }
    }
}

@Composable
private fun WatchStatusGroup(state: WatchUiState, actions: WatchActions) {
    val status = state.status
    val f = rememberUiFormatters()
    val now = rememberNow(60_000L)
    val title = stringResource(R.string.conn_watch_status_title)
    val (pill, tone) = when {
        !status.checked && status.checking -> stringResource(R.string.conn_watch_checking) to StatusTone.NEUTRAL
        !status.wearServicesAvailable -> stringResource(R.string.conn_watch_status_unavailable) to StatusTone.ERROR
        status.withApp.isNotEmpty() -> stringResource(R.string.conn_watch_status_connected) to StatusTone.GOOD
        status.connected.isNotEmpty() -> stringResource(R.string.conn_watch_status_no_app) to StatusTone.WARNING
        else -> stringResource(R.string.conn_watch_status_none) to StatusTone.NEUTRAL
    }
    val details = buildList {
        when {
            !status.wearServicesAvailable -> add(stringResource(R.string.conn_watch_unavailable_detail))
            status.withApp.isNotEmpty() -> status.withApp.forEach { add(nodeLine(it, hasApp = true)) }
            status.connected.isNotEmpty() -> {
                status.withoutApp.forEach { add(nodeLine(it, hasApp = false)) }
                add(stringResource(R.string.conn_watch_no_app_detail))
            }
            status.checked -> add(stringResource(R.string.conn_watch_none_detail))
        }
        if (!state.settings.syncEnabled) {
            add(stringResource(R.string.conn_watch_sync_off_detail))
        } else {
            status.lastSyncAt?.let { add(stringResource(R.string.conn_watch_last_sync, f.duration.since(now - it))) }
            if (status.lastSyncFailed) add(stringResource(R.string.conn_watch_sync_failed_detail))
        }
    }
    Group(title = stringResource(R.string.conn_watch_section_status)) {
        StatusHeader(title = title, pill = pill, tone = tone, details = details, icon = AppIcons.Watch)
        ButtonRow {
            AppButton(
                text = stringResource(if (state.syncing) R.string.conn_watch_syncing else R.string.conn_watch_sync_now),
                onClick = actions.onSyncNow,
                enabled = !state.syncing && state.settings.syncEnabled,
                leadingIcon = AppIcons.Refresh,
            )
            AppButton(
                text = stringResource(R.string.conn_watch_check_again),
                onClick = actions.onRefresh,
                variant = AppButtonVariant.Text,
                enabled = !status.checking,
            )
        }
    }
}

@Composable
private fun nodeLine(node: WearNode, hasApp: Boolean): String {
    val where = stringResource(if (node.nearby) R.string.conn_watch_node_nearby else R.string.conn_watch_node_remote)
    val app = stringResource(if (hasApp) R.string.conn_watch_node_app else R.string.conn_watch_node_no_app)
    return listOf(node.displayName, where, app).joinToString(stringResource(R.string.conn_dot_separator))
}

@Composable
private fun InstallGroup() {
    Group(title = stringResource(R.string.conn_watch_section_install), footer = stringResource(R.string.conn_watch_install_footer)) {
        BodyText(stringResource(R.string.conn_watch_install_intro))
        Steps(
            listOf(
                stringResource(R.string.conn_watch_install_step_dev),
                stringResource(R.string.conn_watch_install_step_debug),
                stringResource(R.string.conn_watch_install_step_pair),
                stringResource(R.string.conn_watch_install_step_adb),
                stringResource(R.string.conn_watch_install_step_install, WEAR_APK),
                stringResource(R.string.conn_watch_install_step_open),
            ),
        )
        CopyLine("adb pair 192.168.1.20:37099")
        CopyLine("adb connect 192.168.1.20:42135")
        CopyLine("adb install -r $WEAR_APK")
        HelpText(stringResource(R.string.conn_watch_install_ip_hint))
    }
}

internal fun modeLabel(mode: WatchRingMode): Int = when (mode) {
    WatchRingMode.PHONE_AND_WATCH -> R.string.conn_watch_mode_both
    WatchRingMode.WATCH_ONLY -> R.string.conn_watch_mode_watch
    WatchRingMode.PHONE_ONLY -> R.string.conn_watch_mode_phone
}

private fun modeDescription(mode: WatchRingMode): Int = when (mode) {
    WatchRingMode.PHONE_AND_WATCH -> R.string.conn_watch_mode_both_desc
    WatchRingMode.WATCH_ONLY -> R.string.conn_watch_mode_watch_desc
    WatchRingMode.PHONE_ONLY -> R.string.conn_watch_mode_phone_desc
}

/** The body of the "default for new alarms" sheet. */
@Composable
internal fun ColumnScope.RingModeSheetContent(initial: WatchRingMode, onSave: (WatchRingMode, Boolean) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    var applyAll by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        WatchRingMode.entries.forEach { mode ->
            AppListItem(
                headline = stringResource(modeLabel(mode)),
                supporting = stringResource(modeDescription(mode)),
                leading = { AppRadioButton(selected = mode == selected, onClick = null) },
                modifier = Modifier.selectable(selected = mode == selected, role = Role.RadioButton, onClick = { selected = mode }),
            )
        }
        GroupDivider()
        AppListItem(
            headline = stringResource(R.string.conn_watch_mode_apply_all),
            supporting = stringResource(R.string.conn_watch_mode_apply_all_summary),
            trailing = { AppCheckbox(checked = applyAll, onCheckedChange = null) },
            modifier = Modifier.toggleable(value = applyAll, role = Role.Checkbox, onValueChange = { applyAll = it }),
        )
        ButtonRow {
            AppButton(text = stringResource(R.string.conn_save), onClick = { onSave(selected, applyAll) }, leadingIcon = AppIcons.Check)
        }
    }
}
