package io.github.tweeter042.alarmclock.wear.ui.timers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.LinearProgressIndicator
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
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
    val viewModel = wearViewModel { TimersViewModel(it.engine, it.store.state, tickerFlow(it.clock, periodMillis = 250L)) }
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
                    TimerCard(timer, state.now, actions, Modifier.fillMaxWidth().transformedHeight(this, spec))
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
private fun TimerCard(timer: WatchTimer, now: Long, actions: TimerActions, modifier: Modifier) {
    val text = rememberWatchText()
    val look = LocalWearLook.current
    val remaining = TimerLogic.remaining(timer, now)
    val status = when (timer.status) {
        TimerStatus.RUNNING -> text.durationWords(timer.durationMillis)
        TimerStatus.PAUSED -> stringResource(R.string.wear_timer_paused)
        TimerStatus.RINGING -> stringResource(R.string.wear_ring_title_timer)
    }
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = WatchFormats.countdown(remaining),
                style = MaterialTheme.typography.displaySmall.let { s -> look.clockFont?.let { s.copy(fontFamily = it) } ?: s },
                color = if (timer.status == TimerStatus.PAUSED) MaterialTheme.colorScheme.onSurfaceVariant else look.clockDigit,
                maxLines = 1,
            )
            Text(text = status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        LinearProgressIndicator(
            progress = { TimerLogic.progress(timer, now) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            when (timer.status) {
                TimerStatus.RUNNING -> FilledIconButton(onClick = { actions.pause(timer.id) }) {
                    Icon(Icons.Rounded.Pause, contentDescription = stringResource(R.string.wear_timer_pause))
                }
                TimerStatus.PAUSED -> FilledIconButton(onClick = { actions.resume(timer.id) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.wear_timer_resume))
                }
                TimerStatus.RINGING -> Box {}
            }
            FilledTonalIconButton(onClick = { actions.delete(timer.id) }) {
                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.wear_timer_delete))
            }
        }
    }
}
