package io.github.tweeter042.alarmclock.wear.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OpenOnPhoneDialog
import androidx.wear.compose.material3.OpenOnPhoneDialogDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.openOnPhoneDialogCurvedText
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.WatchRing
import io.github.tweeter042.alarmclock.wear.ring.WatchRingActivity
import io.github.tweeter042.alarmclock.wear.sync.ShownAlarm
import io.github.tweeter042.alarmclock.wear.ui.HomeMessage
import io.github.tweeter042.alarmclock.wear.ui.HomeUiState
import io.github.tweeter042.alarmclock.wear.ui.HomeViewModel
import io.github.tweeter042.alarmclock.wear.ui.common.BigTime
import io.github.tweeter042.alarmclock.wear.ui.common.Hint
import io.github.tweeter042.alarmclock.wear.ui.common.WatchPermissions
import io.github.tweeter042.alarmclock.wear.ui.common.rememberPermissionRequests
import io.github.tweeter042.alarmclock.wear.ui.common.rememberWatchText
import io.github.tweeter042.alarmclock.wear.ui.tickerFlow
import io.github.tweeter042.alarmclock.wear.ui.wearViewModel

class HomeActions(
    val toggle: (alarmId: Long, enabled: Boolean) -> Unit = { _, _ -> },
    /** Back to the ring screen of what rings now. */
    val openRing: () -> Unit = {},
    val nap: () -> Unit = {},
    val timers: () -> Unit = {},
    val stopwatch: () -> Unit = {},
    val info: () -> Unit = {},
    val openOnPhone: () -> Unit = {},
    val sync: () -> Unit = {},
    val allowNotifications: () -> Unit = {},
    val allowFullScreen: () -> Unit = {},
    val allowSensors: () -> Unit = {},
    val allowBackgroundHeartRate: () -> Unit = {},
    val clearMessage: () -> Unit = {},
)

@Composable
fun HomeRoute(onNap: () -> Unit, onTimers: () -> Unit, onStopwatch: () -> Unit, onInfo: () -> Unit) {
    val viewModel = wearViewModel { HomeViewModel(it.commands, it.store.state, tickerFlow(it.clock), it.scope) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissions = rememberPermissionRequests()
    val context = LocalContext.current
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(permissions.state.notifications) {
        // The ring screen needs notifications (full-screen intent): ask once at the first start.
        if (!permissions.state.notifications && !askedNotifications) {
            askedNotifications = true
            permissions.requestNotifications()
        }
    }
    HomeScreen(
        state = state,
        permissions = permissions.state,
        actions = HomeActions(
            toggle = viewModel::toggle,
            openRing = { runCatching { context.startActivity(WatchRingActivity.intent(context)) } },
            nap = onNap,
            timers = onTimers,
            stopwatch = onStopwatch,
            info = onInfo,
            openOnPhone = viewModel::openOnPhone,
            sync = viewModel::requestSync,
            allowNotifications = permissions.requestNotifications,
            allowFullScreen = permissions.openFullScreenSettings,
            allowSensors = permissions.requestSensors,
            allowBackgroundHeartRate = permissions.requestBackgroundHeartRate,
            clearMessage = viewModel::clearMessage,
        ),
    )
}

/** Home: the next alarm, every synced alarm with its switch, and the other screens. */
@Composable
fun HomeScreen(state: HomeUiState, permissions: WatchPermissions, actions: HomeActions) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(onClick = actions.nap, buttonSize = EdgeButtonSize.Medium) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                Text(stringResource(R.string.wear_nap))
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            // Its notification may have been swiped away: the way back to the ring screen.
            state.ringing?.let { ring ->
                item(key = "ringing") {
                    RingingButton(ring, actions.openRing, Modifier.fillMaxWidth().transformedHeight(this, spec), SurfaceTransformation(spec))
                }
            }
            item(key = "next") {
                NextAlarmHeader(state, Modifier.fillMaxWidth().transformedHeight(this, spec))
            }
            if (!permissions.notifications) {
                item(key = "allow-notifications") {
                    PermissionButton(
                        label = stringResource(R.string.wear_allow_notifications),
                        detail = stringResource(R.string.wear_allow_notifications_why),
                        icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null) },
                        onClick = actions.allowNotifications,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                    )
                }
            }
            if (permissions.notifications && !permissions.fullScreen) {
                item(key = "allow-full-screen") {
                    PermissionButton(
                        label = stringResource(R.string.wear_allow_full_screen),
                        detail = stringResource(R.string.wear_allow_full_screen_why),
                        icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null) },
                        onClick = actions.allowFullScreen,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                    )
                }
            }
            if (state.smartWakeUsed && !permissions.sensors) {
                item(key = "allow-sensors") {
                    PermissionButton(
                        label = stringResource(R.string.wear_allow_sensors),
                        detail = stringResource(R.string.wear_allow_sensors_why),
                        icon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null) },
                        onClick = actions.allowSensors,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                    )
                }
            } else if (state.smartWakeUsed && permissions.heartRate && !permissions.heartRateInBackground) {
                item(key = "allow-background") {
                    PermissionButton(
                        label = stringResource(R.string.wear_allow_background_sensors),
                        detail = null,
                        icon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null) },
                        onClick = actions.allowBackgroundHeartRate,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                    )
                }
            }
            when {
                !state.synced -> {
                    item(key = "not-synced") { Hint(stringResource(R.string.wear_not_synced_body), Modifier.transformedHeight(this, spec)) }
                    item(key = "sync") {
                        FilledTonalButton(
                            onClick = actions.sync,
                            modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                            transformation = SurfaceTransformation(spec),
                            icon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                            label = { Text(stringResource(R.string.wear_sync_now)) },
                        )
                    }
                }
                state.alarms.isEmpty() -> item(key = "empty") { Hint(stringResource(R.string.wear_no_alarms), Modifier.transformedHeight(this, spec)) }
                else -> {
                    item(key = "alarms-header") {
                        ListHeader(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                            Text(stringResource(R.string.wear_alarms))
                        }
                    }
                    state.alarms.forEach { shown ->
                        item(key = "alarm-${shown.alarm.id}") {
                            AlarmSwitch(
                                shown = shown,
                                use24h = state.use24h,
                                language = state.language,
                                onToggle = { actions.toggle(shown.alarm.id, it) },
                                modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                                transformation = SurfaceTransformation(spec),
                            )
                        }
                    }
                }
            }
            item(key = "timers") {
                NavButton(stringResource(R.string.wear_timers), { Icon(Icons.Rounded.HourglassBottom, contentDescription = null) }, actions.timers, Modifier.fillMaxWidth().transformedHeight(this, spec), SurfaceTransformation(spec))
            }
            item(key = "stopwatch") {
                NavButton(stringResource(R.string.wear_stopwatch), { Icon(Icons.Rounded.Timer, contentDescription = null) }, actions.stopwatch, Modifier.fillMaxWidth().transformedHeight(this, spec), SurfaceTransformation(spec))
            }
            item(key = "open-on-phone") {
                NavButton(stringResource(R.string.wear_open_on_phone), { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) }, actions.openOnPhone, Modifier.fillMaxWidth().transformedHeight(this, spec), SurfaceTransformation(spec))
            }
            item(key = "info") {
                NavButton(stringResource(R.string.wear_info), { Icon(Icons.Rounded.Info, contentDescription = null) }, actions.info, Modifier.fillMaxWidth().transformedHeight(this, spec), SurfaceTransformation(spec))
            }
        }
    }
    HomeMessages(state.message, actions.clearMessage)
}

@Composable
private fun NextAlarmHeader(state: HomeUiState, modifier: Modifier) {
    val text = rememberWatchText()
    val next = state.next
    Column(modifier = modifier.padding(top = 4.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.wear_next_alarm),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (next == null) {
            Text(
                text = stringResource(if (state.synced || !state.loaded) R.string.wear_no_next_alarm else R.string.wear_not_synced_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            BigTime(text.clock(next.at, state.use24h))
            Text(
                text = stringResource(R.string.wear_day_and_until, text.day(next.at, state.now, state.language), text.until(state.now, next.at)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
            val label = text.nextLabel(next)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AlarmSwitch(
    shown: ShownAlarm,
    use24h: Boolean,
    language: String,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier,
    transformation: SurfaceTransformation,
) {
    val text = rememberWatchText()
    val alarm = shown.alarm
    val time = text.clock(alarm.hour, alarm.minute, use24h).full
    val repeat = if (language == WatchState.LANGUAGE_THAI) alarm.repeatSummaryTh else alarm.repeatSummaryEn
    val detail = when {
        shown.pending -> stringResource(R.string.wear_alarm_updating)
        alarm.label.isNotBlank() && repeat.isNotBlank() -> stringResource(R.string.wear_label_and_repeat, alarm.label, repeat)
        alarm.label.isNotBlank() -> alarm.label
        else -> repeat
    }
    val description = stringResource(R.string.wear_alarm_description, time, detail)
    val stateText = stringResource(if (shown.enabled) R.string.wear_alarm_on else R.string.wear_alarm_off)
    val modeText = when (alarm.watchMode) {
        WatchRingMode.PHONE_ONLY -> stringResource(R.string.wear_alarm_phone_only)
        WatchRingMode.WATCH_ONLY -> stringResource(R.string.wear_alarm_watch_only)
        WatchRingMode.PHONE_AND_WATCH -> null
    }
    val smartWakeText = if (alarm.smartWake) stringResource(R.string.wear_alarm_smart_wake) else null
    SwitchButton(
        checked = shown.enabled,
        onCheckedChange = onToggle,
        modifier = modifier.semantics {
            contentDescription = listOfNotNull(description, modeText, smartWakeText).joinToString(", ")
            stateDescription = stateText
        },
        transformation = transformation,
        icon = {
            Icon(
                imageVector = when (alarm.watchMode) {
                    WatchRingMode.PHONE_ONLY -> Icons.Rounded.PhoneAndroid
                    WatchRingMode.WATCH_ONLY -> Icons.Rounded.Watch
                    WatchRingMode.PHONE_AND_WATCH -> Icons.Rounded.Alarm
                },
                contentDescription = null,
            )
        },
        secondaryLabel = if (detail.isBlank()) null else ({ Text(detail, maxLines = 2, overflow = TextOverflow.Ellipsis) }),
        label = { Text(time, style = MaterialTheme.typography.titleMedium, maxLines = 1) },
    )
}

/** "Ringing – open" and what rings: opens the ring screen (Snooze, Dismiss, missions). */
@Composable
private fun RingingButton(ring: WatchRing, onClick: () -> Unit, modifier: Modifier, transformation: SurfaceTransformation) {
    val text = rememberWatchText()
    Button(
        onClick = onClick,
        modifier = modifier,
        transformation = transformation,
        icon = { Icon(Icons.Rounded.Alarm, contentDescription = null) },
        secondaryLabel = { Text(text.ringTitle(ring), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        label = { Text(stringResource(R.string.wear_ringing_open), maxLines = 2, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun NavButton(label: String, icon: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier, transformation: SurfaceTransformation) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        transformation = transformation,
        icon = { icon() },
        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun PermissionButton(
    label: String,
    detail: String?,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier,
    transformation: SurfaceTransformation,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        transformation = transformation,
        icon = { icon() },
        secondaryLabel = detail?.let { { Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis) } },
        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun HomeMessages(message: HomeMessage?, onDismiss: () -> Unit) {
    val openedText = stringResource(R.string.wear_open_on_phone)
    val curvedStyle = OpenOnPhoneDialogDefaults.curvedTextStyle
    OpenOnPhoneDialog(
        visible = message == HomeMessage.OPENED_ON_PHONE,
        onDismissRequest = onDismiss,
        curvedText = {
            openOnPhoneDialogCurvedText(text = openedText, style = curvedStyle)
        },
    )
    AlertDialog(
        visible = message == HomeMessage.TOGGLE_FAILED || message == HomeMessage.OPEN_FAILED,
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (message == HomeMessage.OPEN_FAILED) R.string.wear_open_on_phone_failed else R.string.wear_phone_unreachable),
                textAlign = TextAlign.Center,
            )
        },
        text = if (message == HomeMessage.TOGGLE_FAILED) ({ Text(stringResource(R.string.wear_toggle_failed), textAlign = TextAlign.Center) }) else null,
        edgeButton = { AlertDialogDefaults.EdgeButton(onClick = onDismiss) },
    )
}
