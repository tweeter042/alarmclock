package io.github.tweeter042.alarmclock.wear.ui.timers

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.ui.TimersUiState
import io.github.tweeter042.alarmclock.wear.ui.TimersViewModel
import io.github.tweeter042.alarmclock.wear.ui.theme.LocalWearLook
import io.github.tweeter042.alarmclock.wear.ui.tickerFlow
import io.github.tweeter042.alarmclock.wear.ui.wearViewModel

/**
 * Phone timer [timerId] with its buttons; closes when the timer leaves the phone's active timers
 * (stopped, deleted there or here, reset on the phone).
 */
@Composable
fun PhoneTimerRoute(timerId: Long, onGone: () -> Unit) {
    val viewModel = wearViewModel { TimersViewModel(it.engine, it.store.state, tickerFlow(it.clock, periodMillis = 500L), it.commands, it.scope) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val timer = state.phoneTimer(timerId)
    if (timer == null) {
        if (state.loaded) LaunchedEffect(timerId) { onGone() }
        return
    }
    PhoneTimerScreen(timer, state, onAction = { viewModel.phoneAction(timerId, it) }, onMessageShown = viewModel::clearPhoneUnreachable)
}

/**
 * One of the phone's timers on the watch: its countdown from the phone's end time and the buttons
 * of the phone's timer screen that keep it on the watch ([phoneTimerActions]) — Stop and +1 min
 * while it is up; otherwise Pause / Resume, +1 min and Delete. Each is a request the phone applies
 * like its own button (the result comes back with its timers). While the phone is out of reach the
 * buttons are off.
 */
@Composable
fun PhoneTimerScreen(timer: WearTimer, state: TimersUiState, onAction: (WearTimerAction) -> Unit, onMessageShown: () -> Unit) {
    val look = LocalWearLook.current
    val live = state.live(timer)
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "time") {
                Column(
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(horizontal = 12.dp).semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.wear_timers_on_phone),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = phoneTimerName(timer),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = phoneTimerDigits(timer, state.now, live),
                        style = MaterialTheme.typography.displaySmall.let { s -> look.clockFont?.let { s.copy(fontFamily = it) } ?: s },
                        color = if (live) look.clockDigit else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        text = phoneTimerStatus(timer, state),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }
            }
            buttons(timer).forEachIndexed { index, button ->
                item(key = "button-${button.action}") {
                    val modifier = Modifier.fillMaxWidth().transformedHeight(this, spec)
                    val transformation = SurfaceTransformation(spec)
                    val label = stringResource(button.label)
                    if (index == 0) {
                        Button(
                            onClick = { onAction(button.action) },
                            enabled = live,
                            modifier = modifier,
                            transformation = transformation,
                            icon = { Icon(button.icon, contentDescription = null) },
                            label = { Text(label, maxLines = 1) },
                        )
                    } else {
                        FilledTonalButton(
                            onClick = { onAction(button.action) },
                            enabled = live,
                            modifier = modifier,
                            transformation = transformation,
                            icon = { Icon(button.icon, contentDescription = null) },
                            label = { Text(label, maxLines = 1) },
                        )
                    }
                }
            }
        }
    }
    AlertDialog(
        visible = state.phoneUnreachable,
        onDismissRequest = onMessageShown,
        title = { Text(stringResource(R.string.wear_phone_unreachable), textAlign = TextAlign.Center) },
        edgeButton = { AlertDialogDefaults.EdgeButton(onClick = onMessageShown) },
    )
}

private class PhoneTimerButton(val action: WearTimerAction, val label: Int, val icon: ImageVector)

/**
 * The phone timer screen's buttons for [timer]'s state, the main one first. Every one keeps the
 * timer on the watch or deletes it on purpose: no Reset, which leaves the timer idle on the phone,
 * and idle phone timers are not listed on the watch (it would vanish like a Delete).
 */
internal fun phoneTimerActions(timer: WearTimer): List<WearTimerAction> = when (timer.state) {
    WearTimerState.RINGING -> listOf(WearTimerAction.STOP, WearTimerAction.ADD_MINUTE)
    WearTimerState.RUNNING -> listOf(WearTimerAction.PAUSE, WearTimerAction.ADD_MINUTE, WearTimerAction.DELETE)
    WearTimerState.PAUSED -> listOf(WearTimerAction.RESUME, WearTimerAction.ADD_MINUTE, WearTimerAction.DELETE)
    // Not shown under "On phone" (PhoneTimers.shown): it stays on the phone.
    WearTimerState.IDLE -> listOf(WearTimerAction.DELETE)
}

private fun buttons(timer: WearTimer): List<PhoneTimerButton> = phoneTimerActions(timer).mapNotNull { action ->
    when (action) {
        WearTimerAction.STOP -> PhoneTimerButton(action, R.string.wear_action_stop, Icons.Rounded.Stop)
        WearTimerAction.ADD_MINUTE -> PhoneTimerButton(action, R.string.wear_action_add_minute, Icons.Rounded.Add)
        WearTimerAction.PAUSE -> PhoneTimerButton(action, R.string.wear_timer_pause, Icons.Rounded.Pause)
        WearTimerAction.RESUME -> PhoneTimerButton(action, R.string.wear_timer_resume, Icons.Rounded.PlayArrow)
        WearTimerAction.DELETE -> PhoneTimerButton(action, R.string.wear_timer_delete, Icons.Rounded.Delete)
        // Not offered on the watch (see phoneTimerActions).
        WearTimerAction.RESET -> null
    }
}
