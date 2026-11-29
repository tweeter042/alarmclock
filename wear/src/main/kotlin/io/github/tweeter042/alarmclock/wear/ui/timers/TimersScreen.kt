package io.github.tweeter042.alarmclock.wear.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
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
)

@Composable
fun TimersRoute(onNewTimer: () -> Unit) {
    val viewModel = wearViewModel { TimersViewModel(it.engine, it.store.state, tickerFlow(it.clock, periodMillis = 500L)) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TimersScreen(
        state,
        TimerActions(start = viewModel::start, pause = viewModel::pause, resume = viewModel::resume, delete = viewModel::delete, newTimer = onNewTimer),
    )
}

/** Timers on the watch: running ones with their controls, quick starts, a new one. */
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
