package io.github.tweeter042.alarmclock.wear.ui.nap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.sync.NapResult
import io.github.tweeter042.alarmclock.wear.ui.NapUiState
import io.github.tweeter042.alarmclock.wear.ui.NapViewModel
import io.github.tweeter042.alarmclock.wear.ui.common.Hint
import io.github.tweeter042.alarmclock.wear.ui.common.rememberWatchText
import io.github.tweeter042.alarmclock.wear.ui.wearViewModel

/** Nap lengths offered on the watch (minutes). */
val NAP_CHOICES = listOf(5, 10, 20, 30)

@Composable
fun NapRoute(onDone: () -> Unit) {
    val viewModel = wearViewModel { NapViewModel(it.engine, it.commands, it.store.state) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    NapScreen(
        state = state,
        onNap = viewModel::nap,
        onCancelLocalNap = viewModel::cancelLocalNap,
        onResultSeen = {
            viewModel.clearResult()
            onDone()
        },
    )
}

/** Nap: 5, 10, 20 or 30 minutes. The phone sets it; with the phone away the watch rings itself. */
@Composable
fun NapScreen(state: NapUiState, onNap: (Int) -> Unit, onCancelLocalNap: () -> Unit, onResultSeen: () -> Unit) {
    val text = rememberWatchText()
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "header") {
                ListHeader(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.wear_nap))
                }
            }
            val nap = state.localNap
            if (nap != null) {
                item(key = "local") {
                    Hint(
                        stringResource(R.string.wear_nap_until, text.clock(nap.until, state.use24h).full),
                        Modifier.transformedHeight(this, spec),
                    )
                }
                item(key = "cancel") {
                    OutlinedButton(
                        onClick = onCancelLocalNap,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        icon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                        label = { Text(stringResource(R.string.wear_nap_cancel)) },
                    )
                }
            }
            item(key = "choose") {
                Text(
                    text = stringResource(R.string.wear_nap_choose),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            NAP_CHOICES.chunked(2).forEachIndexed { index, pair ->
                item(key = "row-$index") {
                    Row(
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        pair.forEach { minutes ->
                            FilledTonalButton(
                                onClick = { onNap(minutes) },
                                enabled = !state.busy,
                                modifier = Modifier.weight(1f),
                                icon = { Icon(Icons.Rounded.Bedtime, contentDescription = null) },
                                label = { Text(text.minutes(minutes), maxLines = 2) },
                            )
                        }
                    }
                }
            }
        }
    }
    val result = state.result
    AlertDialog(
        visible = result != null,
        onDismissRequest = onResultSeen,
        icon = { Icon(Icons.Rounded.Bedtime, contentDescription = null) },
        title = {
            Text(
                text = when (result) {
                    is NapResult.OnWatch -> stringResource(R.string.wear_nap_on_watch)
                    else -> stringResource(R.string.wear_nap_on_phone)
                },
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = when (result) {
                    is NapResult.OnWatch -> stringResource(R.string.wear_nap_until, text.clock(result.until, state.use24h).full)
                    is NapResult.OnPhone -> stringResource(R.string.wear_nap_on_phone_detail, text.minutes(result.minutes))
                    null -> ""
                },
                textAlign = TextAlign.Center,
            )
        },
        edgeButton = { AlertDialogDefaults.EdgeButton(onClick = onResultSeen) },
    )
}
