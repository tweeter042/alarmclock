package io.github.tweeter042.alarmclock.wear.ui.nap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TextButton
import androidx.wear.compose.material3.TextButtonDefaults
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.sync.NapResult
import io.github.tweeter042.alarmclock.wear.ui.NapUiState
import io.github.tweeter042.alarmclock.wear.ui.NapViewModel
import io.github.tweeter042.alarmclock.wear.ui.common.Hint
import io.github.tweeter042.alarmclock.wear.ui.common.rememberWatchText
import io.github.tweeter042.alarmclock.wear.ui.wearViewModel

/** A round nap button: the minutes big, the unit underneath. */
@Composable
private fun NapButton(minutes: Int, enabled: Boolean, onClick: () -> Unit) {
    val text = rememberWatchText()
    val description = text.minutes(minutes)
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(TextButtonDefaults.LargeButtonSize).semantics(mergeDescendants = true) { contentDescription = description },
        colors = TextButtonDefaults.filledTonalTextButtonColors(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(minutes.toString(), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(stringResource(R.string.wear_minutes_unit), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

/** Nap lengths offered on the watch (minutes). */
val NAP_CHOICES = listOf(5, 10, 20, 30)

@Composable
fun NapRoute(onDone: () -> Unit) {
    val viewModel = wearViewModel { NapViewModel(it.engine, it.commands, it.store.state, it.scope) }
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

/**
 * Nap: 5, 10, 20 or 30 minutes. The phone sets it (the watch keeps a backup that rings if the
 * phone's ring does not reach it); with the phone away the watch rings itself.
 */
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
                // Only the watch's own nap is cancelled here; the phone's nap is the phone's.
                if (!nap.phoneNap) {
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
            }
            NAP_CHOICES.chunked(2).forEachIndexed { index, pair ->
                item(key = "row-$index") {
                    Row(
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    ) {
                        pair.forEach { minutes -> NapButton(minutes, enabled = !state.busy, onClick = { onNap(minutes) }) }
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
