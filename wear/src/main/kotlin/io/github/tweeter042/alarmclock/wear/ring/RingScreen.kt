package io.github.tweeter042.alarmclock.wear.ring

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.ui.common.BigTime
import io.github.tweeter042.alarmclock.wear.ui.common.rememberWatchText
import kotlinx.coroutines.delay

/** The main ring view: what rings and the time, Snooze above a big Dismiss at the bottom edge. */
@Composable
fun RingScreen(
    ring: WatchRing,
    mode: DismissMode,
    use24h: Boolean,
    now: () -> Long,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val text = rememberWatchText()
    var time by remember { mutableLongStateOf(now()) }
    LaunchedEffect(Unit) {
        while (true) {
            time = now()
            delay(1_000L)
        }
    }
    val timer = ring.origin == RingOrigin.LOCAL_TIMER || ring.key.kind == RingKind.TIMER
    val canSnooze = ring.snoozeAllowed && ring.origin != RingOrigin.TEST
    val onPhone = mode == DismissMode.OnPhone
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            when {
                !onPhone -> EdgeButton(onClick = onDismiss, buttonSize = EdgeButtonSize.Large) {
                    Icon(Icons.Rounded.AlarmOff, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(stringResource(if (timer || ring.origin == RingOrigin.TEST) R.string.wear_action_stop else R.string.wear_action_dismiss))
                }
                canSnooze -> EdgeButton(onClick = onSnooze, buttonSize = EdgeButtonSize.Large) {
                    Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(snoozeLabel(ring, timer))
                }
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "head") {
                Column(
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = when {
                            ring.origin == RingOrigin.TEST -> Icons.Rounded.Vibration
                            timer -> Icons.Rounded.HourglassBottom
                            ring.key.kind == RingKind.NAP || ring.origin == RingOrigin.SMART_WAKE -> Icons.Rounded.Bedtime
                            else -> Icons.Rounded.Alarm
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = text.ringTitle(ring),
                        modifier = Modifier.padding(top = 2.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BigTime(text.clock(time, use24h), style = MaterialTheme.typography.displayLarge)
                    if (ring.origin == RingOrigin.SMART_WAKE) {
                        Text(
                            text = stringResource(R.string.wear_ring_smart_wake_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            if (onPhone) {
                item(key = "on-phone") {
                    Column(
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec).padding(top = 4.dp).semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text(
                            text = stringResource(R.string.wear_ring_finish_on_phone),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.wear_ring_finish_on_phone_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else if (canSnooze) {
                item(key = "snooze") {
                    FilledTonalButton(
                        onClick = onSnooze,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        icon = { Icon(Icons.Rounded.Snooze, contentDescription = null) },
                        label = { Text(snoozeLabel(ring, timer), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
    }
}

@Composable
private fun snoozeLabel(ring: WatchRing, timer: Boolean): String =
    if (timer) stringResource(R.string.wear_action_add_minute) else stringResource(R.string.wear_action_snooze_minutes, ring.snoozeMinutes)
