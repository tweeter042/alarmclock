package io.github.tweeter042.alarmclock.wear.ui.stopwatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.clock.StopwatchLogic
import io.github.tweeter042.alarmclock.wear.clock.StopwatchNow
import io.github.tweeter042.alarmclock.wear.clock.StopwatchState
import io.github.tweeter042.alarmclock.wear.ui.LocalWatchGraph
import io.github.tweeter042.alarmclock.wear.ui.StopwatchViewModel
import io.github.tweeter042.alarmclock.wear.ui.format.WatchFormats
import io.github.tweeter042.alarmclock.wear.ui.theme.LocalWearLook
import io.github.tweeter042.alarmclock.wear.ui.wearViewModel

@Composable
fun StopwatchRoute() {
    val viewModel = wearViewModel { StopwatchViewModel(it.engine, it.store.state) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clock = LocalWatchGraph.current.clock
    StopwatchScreen(state, now = { clock.stopwatchNow() }, onStartPause = viewModel::startOrPause, onLapReset = viewModel::lapOrReset)
}

/** Stopwatch on the watch (keeps running with the screen off; laps listed below). */
@Composable
fun StopwatchScreen(state: StopwatchState, now: () -> StopwatchNow, onStartPause: () -> Unit, onLapReset: () -> Unit) {
    val look = LocalWearLook.current
    var elapsed by remember { mutableLongStateOf(StopwatchLogic.elapsed(state, now())) }
    LaunchedEffect(state) {
        elapsed = StopwatchLogic.elapsed(state, now())
        while (state.running) {
            withFrameMillis { elapsed = StopwatchLogic.elapsed(state, now()) }
        }
    }
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "time") {
                Column(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.wear_stopwatch),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = WatchFormats.duration(elapsed, centis = true),
                        modifier = Modifier.semantics { },
                        style = MaterialTheme.typography.displaySmall.let { s -> look.clockFont?.let { s.copy(fontFamily = it) } ?: s },
                        color = look.clockDigit,
                        maxLines = 1,
                    )
                }
            }
            item(key = "controls") {
                Row(
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(onClick = onLapReset, enabled = state.running || !state.isReset) {
                        if (state.running) {
                            Icon(Icons.Rounded.Flag, contentDescription = stringResource(R.string.wear_stopwatch_lap))
                        } else {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.wear_stopwatch_reset))
                        }
                    }
                    FilledIconButton(onClick = onStartPause, modifier = Modifier.size(IconButtonDefaults.LargeButtonSize)) {
                        val description = stringResource(
                            when {
                                state.running -> R.string.wear_stopwatch_pause
                                state.isReset -> R.string.wear_stopwatch_start
                                else -> R.string.wear_stopwatch_resume
                            },
                        )
                        Icon(if (state.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = description, modifier = Modifier.size(IconButtonDefaults.LargeIconSize))
                    }
                }
            }
            val laps = StopwatchLogic.lapDurations(state.laps)
            laps.withIndex().reversed().forEach { (index, lap) ->
                item(key = "lap-$index") {
                    Row(
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(horizontal = 16.dp, vertical = 2.dp).semantics(mergeDescendants = true) {},
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.wear_stopwatch_lap_number, index + 1), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(WatchFormats.duration(lap, centis = true), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}
