package io.github.tweeter042.alarmclock.wear.ui.info

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.tweeter042.alarmclock.wear.BuildConfig
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.ui.InfoUiState
import io.github.tweeter042.alarmclock.wear.ui.InfoViewModel
import io.github.tweeter042.alarmclock.wear.ui.common.InfoRow
import io.github.tweeter042.alarmclock.wear.ui.common.WatchPermissions
import io.github.tweeter042.alarmclock.wear.ui.common.rememberPermissionRequests
import io.github.tweeter042.alarmclock.wear.ui.common.rememberWatchText
import io.github.tweeter042.alarmclock.wear.ui.tickerFlow
import io.github.tweeter042.alarmclock.wear.ui.wearViewModel

class InfoActions(
    val checkPhone: () -> Unit = {},
    val syncNow: () -> Unit = {},
    val allowSensors: () -> Unit = {},
    val allowBackground: () -> Unit = {},
    val clearSyncResult: () -> Unit = {},
)

@Composable
fun InfoRoute() {
    val viewModel = wearViewModel { InfoViewModel(it.commands, it.store.state, tickerFlow(it.clock), it.scope) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissions = rememberPermissionRequests()
    LaunchedEffect(Unit) { viewModel.checkPhone() }
    InfoScreen(
        state = state,
        permissions = permissions.state,
        version = BuildConfig.VERSION_NAME,
        actions = InfoActions(
            checkPhone = viewModel::checkPhone,
            syncNow = viewModel::syncNow,
            allowSensors = permissions.requestSensors,
            allowBackground = permissions.requestBackgroundHeartRate,
            clearSyncResult = viewModel::clearSyncResult,
        ),
    )
}

/** Watch & sync: phone connection, last sync, what rings on the watch, smart wake, version. */
@Composable
fun InfoScreen(state: InfoUiState, permissions: WatchPermissions, version: String, actions: InfoActions) {
    val text = rememberWatchText()
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(onClick = actions.syncNow, buttonSize = EdgeButtonSize.Medium) {
                Icon(Icons.Rounded.Sync, contentDescription = null)
                Text(stringResource(R.string.wear_sync_now))
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "header") {
                ListHeader(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.wear_info), textAlign = TextAlign.Center)
                }
            }
            item(key = "phone") {
                val phone = state.phone
                val value = when {
                    state.checking -> stringResource(R.string.wear_phone_checking)
                    phone.reachable == true && !phone.phoneName.isNullOrBlank() -> stringResource(R.string.wear_phone_connected_name, phone.phoneName)
                    phone.reachable == true -> stringResource(R.string.wear_phone_connected)
                    phone.reachable == false -> stringResource(R.string.wear_phone_not_reachable)
                    else -> stringResource(R.string.wear_phone_checking)
                }
                InfoRow(stringResource(R.string.wear_info_phone), value, Modifier.transformedHeight(this, spec))
            }
            item(key = "check") {
                FilledTonalButton(
                    onClick = actions.checkPhone,
                    enabled = !state.checking,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    icon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                    label = { Text(stringResource(R.string.wear_check_phone)) },
                )
            }
            item(key = "last-sync") {
                val at = state.lastSyncAt
                val value = if (at == null) {
                    stringResource(R.string.wear_never)
                } else {
                    stringResource(R.string.wear_day_and_time, text.day(at, state.now, state.language), text.clock(at, state.use24h).full)
                }
                InfoRow(stringResource(R.string.wear_info_last_sync), value, Modifier.transformedHeight(this, spec))
            }
            item(key = "watch-alarms") {
                InfoRow(
                    stringResource(R.string.wear_info_watch_alarms),
                    pluralStringResource(R.plurals.wear_watch_alarms_count, state.watchAlarms, state.watchAlarms),
                    Modifier.transformedHeight(this, spec),
                )
            }
            item(key = "smart-wake") {
                val session = state.smartWake
                val last = state.lastSmartWake
                val value = when {
                    session != null && session.isAlive(state.now) ->
                        stringResource(R.string.wear_smart_wake_watching, text.clock(session.occurrenceAt, state.use24h).full)
                    last?.triggeredAt != null && last.reason != null ->
                        stringResource(R.string.wear_smart_wake_last, text.clock(last.triggeredAt, state.use24h).full, text.smartWakeReason(last.reason))
                    last != null -> stringResource(R.string.wear_smart_wake_on_time)
                    else -> stringResource(R.string.wear_smart_wake_none)
                }
                InfoRow(stringResource(R.string.wear_info_smart_wake), value, Modifier.transformedHeight(this, spec))
            }
            item(key = "sensors") {
                val value = stringResource(if (permissions.sensors) R.string.wear_sensors_allowed else R.string.wear_sensors_motion_only)
                InfoRow(stringResource(R.string.wear_info_sensors), value, Modifier.transformedHeight(this, spec))
            }
            if (!permissions.sensors) {
                item(key = "allow-sensors") {
                    FilledTonalButton(
                        onClick = actions.allowSensors,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        icon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null) },
                        label = { Text(stringResource(R.string.wear_allow_sensors)) },
                        secondaryLabel = { Text(stringResource(R.string.wear_allow_sensors_why), maxLines = 3) },
                    )
                }
            } else if (!permissions.heartRateInBackground) {
                item(key = "allow-background") {
                    FilledTonalButton(
                        onClick = actions.allowBackground,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        icon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null) },
                        label = { Text(stringResource(R.string.wear_allow_background_sensors), maxLines = 3) },
                    )
                }
            }
            item(key = "version") {
                InfoRow(stringResource(R.string.wear_info_version), version, Modifier.transformedHeight(this, spec))
            }
        }
    }
    AlertDialog(
        visible = state.syncResult != null,
        onDismissRequest = actions.clearSyncResult,
        title = {
            Text(
                stringResource(if (state.syncResult == true) R.string.wear_sync_requested else R.string.wear_phone_unreachable),
                textAlign = TextAlign.Center,
            )
        },
        edgeButton = { AlertDialogDefaults.EdgeButton(onClick = actions.clearSyncResult) },
    )
}
