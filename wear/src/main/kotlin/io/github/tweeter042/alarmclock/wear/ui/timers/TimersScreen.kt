package io.github.tweeter042.alarmclock.wear.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwipeToReveal
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.tweeter042.alarmclock.shared.wear.WearTimer
import io.github.tweeter042.alarmclock.shared.wear.WearTimerState
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.clock.TimerLogic
import io.github.tweeter042.alarmclock.wear.clock.TimerStatus
import io.github.tweeter042.alarmclock.wear.clock.WatchTimer
import io.github.tweeter042.alarmclock.wear.ui.TimersUiState
import io.github.tweeter042.alarmclock.wear.ui.TimersViewModel
import io.github.tweeter042.alarmclock.wear.ui.common.Hint
import io.github.tweeter042.alarmclock.wear.ui.common.rememberWatchText
import io.github.tweeter042.alarmclock.wear.ui.format.WatchFormats
import io.github.tweeter042.alarmclock.wear.ui.theme.LocalWearLook
import io.github.tweeter042.alarmclock.wear.ui.tickerFlow
import io.github.tweeter042.alarmclock.wear.ui.wearViewModel

/** Quick-start durations offered besides the recent ones. */
val TIMER_PRESETS_MILLIS = listOf(1, 3, 5, 10, 15, 30).map { it * 60_000L }

class TimerActions(
    val start: (Long) -> Unit = {},
    val pause: (Long) -> Unit = {},
    val resume: (Long) -> Unit = {},
    val delete: (Long) -> Unit = {},
    val newTimer: () -> Unit = {},
    /** Opens phone timer [id] ("On phone"): its buttons are requests to the phone. */
    val openPhoneTimer: (Long) -> Unit = {},
)

@Composable
fun TimersRoute(onNewTimer: () -> Unit, onPhoneTimer: (Long) -> Unit) {
    val viewModel = wearViewModel { TimersViewModel(it.engine, it.store.state, tickerFlow(it.clock, periodMillis = 500L), it.commands, it.scope) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TimersScreen(
        state,
        TimerActions(
            start = viewModel::start,
            pause = viewModel::pause,
            resume = viewModel::resume,
            delete = viewModel::delete,
            newTimer = onNewTimer,
            openPhoneTimer = onPhoneTimer,
        ),
    )
}

/**
 * Timers on the watch: running ones with their controls, the phone's own under "On phone" (tap
 * for their buttons; "Not connected" while the phone is out of reach), quick starts, a new one.
 */
@Composable
fun TimersScreen(state: TimersUiState, actions: TimerActions) {
    val text = rememberWatchText()
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(onClick = actions.newTimer, enabled = state.canAdd, buttonSize = EdgeButtonSize.Medium) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                Text(stringResource(R.string.wear_timer_new))
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "header") {
                ListHeader(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.wear_timers))
                }
            }
            state.timers.forEach { timer ->
                item(key = "timer-${timer.id}") {
                    TimerItem(timer, state.now, state.use24h, actions, Modifier.fillMaxWidth().transformedHeight(this, spec), SurfaceTransformation(spec))
                }
            }
            if (!state.canAdd) {
                item(key = "limit") { Hint(stringResource(R.string.wear_timer_limit), Modifier.transformedHeight(this, spec)) }
            }
            if (state.phoneTimers.isNotEmpty()) {
                item(key = "phone-header") {
                    ListHeader(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                        Text(stringResource(R.string.wear_timers_on_phone))
                    }
                }
                if (!state.phoneConnected) {
                    item(key = "phone-offline") { Hint(stringResource(R.string.wear_timer_not_connected), Modifier.transformedHeight(this, spec)) }
                }
                state.phoneTimers.forEach { timer ->
                    item(key = "phone-${timer.id}") {
                        PhoneTimerItem(timer, state, actions, Modifier.fillMaxWidth().transformedHeight(this, spec), SurfaceTransformation(spec))
                    }
                }
            }
            item(key = "quick") {
                Text(
                    text = stringResource(R.string.wear_timer_quick),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(top = 6.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            val presets = (state.recent + TIMER_PRESETS_MILLIS).distinct().take(TimerLogic.MAX_RECENT + 4)
            presets.chunked(2).forEachIndexed { index, pair ->
                item(key = "presets-$index") {
                    Row(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { millis ->
                            FilledTonalButton(
                                onClick = { actions.start(millis) },
                                enabled = state.canAdd,
                                modifier = Modifier.weight(1f),
                                label = { Text(text.durationWords(millis), maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerItem(timer: WatchTimer, now: Long, use24h: Boolean, actions: TimerActions, modifier: Modifier, transformation: SurfaceTransformation) {
    val text = rememberWatchText()
    val look = LocalWearLook.current
    val deleteLabel = stringResource(R.string.wear_timer_delete)
    val remaining = TimerLogic.remaining(timer, now)
    val status = when (timer.status) {
        TimerStatus.RUNNING -> stringResource(R.string.wear_timer_ends_at, text.clock(timer.endAt ?: now, use24h).full)
        TimerStatus.PAUSED -> stringResource(R.string.wear_timer_paused)
        TimerStatus.RINGING -> stringResource(R.string.wear_ring_title_timer)
    }
    val onClick = when (timer.status) {
        TimerStatus.RUNNING -> { { actions.pause(timer.id) } }
        TimerStatus.PAUSED -> { { actions.resume(timer.id) } }
        TimerStatus.RINGING -> { { actions.delete(timer.id) } }
    }
    // Swipe left (or long-press) to delete; tap pauses or resumes.
    SwipeToReveal(
        primaryAction = {
            PrimaryActionButton(
                onClick = { actions.delete(timer.id) },
                icon = { Icon(Icons.Rounded.Delete, contentDescription = deleteLabel) },
                text = { Text(deleteLabel) },
            )
        },
        onSwipePrimaryAction = { actions.delete(timer.id) },
        modifier = modifier,
    ) {
        FilledTonalButton(
            onClick = onClick,
            onLongClick = { actions.delete(timer.id) },
            onLongClickLabel = deleteLabel,
            modifier = Modifier.fillMaxWidth(),
            transformation = transformation,
            icon = {
                Icon(
                    imageVector = when (timer.status) {
                        TimerStatus.RUNNING -> Icons.Rounded.Pause
                        TimerStatus.PAUSED -> Icons.Rounded.PlayArrow
                        TimerStatus.RINGING -> Icons.Rounded.Stop
                    },
                    contentDescription = stringResource(
                        when (timer.status) {
                            TimerStatus.RUNNING -> R.string.wear_timer_pause
                            TimerStatus.PAUSED -> R.string.wear_timer_resume
                            TimerStatus.RINGING -> R.string.wear_action_stop
                        },
                    ),
                )
            },
            secondaryLabel = { Text(status, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            label = {
                Text(
                    text = WatchFormats.countdown(remaining),
                    style = MaterialTheme.typography.titleLarge.let { s -> look.clockFont?.let { s.copy(fontFamily = it) } ?: s },
                    color = if (timer.status == TimerStatus.PAUSED) MaterialTheme.colorScheme.onSurfaceVariant else look.clockDigit,
                    maxLines = 1,
                )
            },
        )
    }
}

/** A phone timer under "On phone": its countdown (from the phone's end time), name and state; tap for its buttons. */
@Composable
private fun PhoneTimerItem(timer: WearTimer, state: TimersUiState, actions: TimerActions, modifier: Modifier, transformation: SurfaceTransformation) {
    val look = LocalWearLook.current
    val live = state.live(timer)
    val ringing = live && timer.state == WearTimerState.RINGING
    val details = stringResource(R.string.wear_timer_name_and_status, phoneTimerName(timer), phoneTimerStatus(timer, state))
    val icon = phoneTimerIcon(timer)
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Text(
            text = phoneTimerDigits(timer, state.now, live),
            style = MaterialTheme.typography.titleLarge.let { s -> look.clockFont?.let { s.copy(fontFamily = it) } ?: s },
            color = if (ringing) MaterialTheme.colorScheme.onPrimary else if (live && timer.state == WearTimerState.RUNNING) look.clockDigit else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
    if (ringing) {
        // Up on the phone: it rings there; here it stands out until it is stopped.
        Button(
            onClick = { actions.openPhoneTimer(timer.id) },
            modifier = modifier,
            transformation = transformation,
            icon = { Icon(icon, contentDescription = null) },
            secondaryLabel = { Text(details, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            label = content,
        )
    } else {
        FilledTonalButton(
            onClick = { actions.openPhoneTimer(timer.id) },
            modifier = modifier,
            transformation = transformation,
            icon = { Icon(icon, contentDescription = null) },
            secondaryLabel = { Text(details, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            label = content,
        )
    }
}

/** The phone timer's name, or "5 min timer". */
@Composable
internal fun phoneTimerName(timer: WearTimer): String =
    timer.label.ifBlank { stringResource(R.string.wear_phone_timer_default_label, rememberWatchText().durationWords(timer.durationMillis)) }

/** "Ends at 14:20", "Paused", "Ready", "Time's up" — "Not connected" while the phone is out of reach. */
@Composable
internal fun phoneTimerStatus(timer: WearTimer, state: TimersUiState): String {
    val text = rememberWatchText()
    if (!state.live(timer)) return stringResource(R.string.wear_timer_not_connected)
    return when (timer.state) {
        WearTimerState.RUNNING -> stringResource(R.string.wear_timer_ends_at, text.clock(timer.endAt ?: state.now, state.use24h).full)
        WearTimerState.PAUSED -> stringResource(R.string.wear_timer_paused)
        WearTimerState.IDLE -> stringResource(R.string.wear_timer_ready)
        WearTimerState.RINGING -> stringResource(R.string.wear_ring_title_timer)
    }
}

/** The countdown of a phone timer; while the phone is out of reach a running or ringing one is unknown. */
@Composable
internal fun phoneTimerDigits(timer: WearTimer, now: Long, live: Boolean): String =
    if (!live && (timer.state == WearTimerState.RUNNING || timer.state == WearTimerState.RINGING)) {
        stringResource(R.string.wear_timer_unknown_time)
    } else {
        WatchFormats.countdown(timer.remainingAt(now))
    }

internal fun phoneTimerIcon(timer: WearTimer) = when (timer.state) {
    WearTimerState.RUNNING -> Icons.Rounded.HourglassBottom
    WearTimerState.PAUSED -> Icons.Rounded.Pause
    WearTimerState.IDLE -> Icons.Rounded.Timer
    WearTimerState.RINGING -> Icons.Rounded.Alarm
}
