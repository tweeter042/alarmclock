package io.github.tweeter042.alarmclock.wear.ring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.ui.common.rotaryVerticalScroll
import io.github.tweeter042.alarmclock.wear.ui.common.BigTime
import io.github.tweeter042.alarmclock.wear.ui.common.rememberWatchText
import kotlinx.coroutines.delay

/**
 * The main ring view: what rings and the time in the upper half, two big round buttons in the
 * lower half (Snooze, Dismiss). With a mission only the phone can run, the watch says so and
 * offers Snooze only. Scrolls if large text needs the room.
 */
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
    val snoozeLabel = if (timer) stringResource(R.string.wear_action_add_minute) else stringResource(R.string.wear_action_snooze)
    val snoozeDescription = if (timer) snoozeLabel else stringResource(R.string.wear_action_snooze_minutes, ring.snoozeMinutes)
    val dismissLabel = stringResource(if (timer || ring.origin == RingOrigin.TEST) R.string.wear_action_stop else R.string.wear_action_dismiss)
    val scroll = rememberScrollState()
    ScreenScaffold(scrollState = scroll) { contentPadding ->
        BoxWithConstraints {
            Column(
                modifier = Modifier
                    .rotaryVerticalScroll(scroll)
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .padding(contentPadding)
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (!onPhone) {
                    Icon(
                        imageVector = when {
                            ring.origin == RingOrigin.TEST -> Icons.Rounded.Vibration
                            timer -> Icons.Rounded.HourglassBottom
                            ring.key.kind == RingKind.NAP || ring.origin == RingOrigin.SMART_WAKE -> Icons.Rounded.Bedtime
                            else -> Icons.Rounded.Alarm
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = text.ringTitle(ring),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                BigTime(text.clock(time, use24h), style = if (onPhone) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge)
                if (ring.origin == RingOrigin.SMART_WAKE) {
                    Text(
                        text = stringResource(R.string.wear_ring_smart_wake_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.size(4.dp))
                if (onPhone) {
                    OnPhoneNotice()
                    if (canSnooze) {
                        RoundAction(Icons.Rounded.Snooze, snoozeLabel, snoozeDescription, filled = true, onClick = onSnooze, modifier = Modifier.padding(top = 6.dp))
                    }
                    Text(
                        text = stringResource(R.string.wear_ring_finish_on_phone_detail),
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                } else if (LocalDensity.current.fontScale > LARGE_TEXT_SCALE) {
                    // Large text: full-width buttons whose labels can wrap (scroll for the second).
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Icon(Icons.Rounded.AlarmOff, contentDescription = null) },
                        label = { Text(dismissLabel, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    )
                    if (canSnooze) {
                        FilledTonalButton(
                            onClick = onSnooze,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            icon = { Icon(Icons.Rounded.Snooze, contentDescription = null) },
                            label = { Text(snoozeDescription, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                        if (canSnooze) RoundAction(Icons.Rounded.Snooze, snoozeLabel, snoozeDescription, filled = false, onClick = onSnooze)
                        RoundAction(Icons.Rounded.AlarmOff, dismissLabel, dismissLabel, filled = true, onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun OnPhoneNotice() {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
        Text(
            text = stringResource(R.string.wear_ring_finish_on_phone),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

/** A big round button with a short label underneath (easy to hit half asleep). */
@Composable
private fun RoundAction(icon: ImageVector, label: String, description: String, filled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val size = Modifier.size(IconButtonDefaults.LargeButtonSize)
        if (filled) {
            FilledIconButton(onClick = onClick, modifier = size) {
                Icon(icon, contentDescription = description, modifier = Modifier.size(IconButtonDefaults.LargeIconSize))
            }
        } else {
            FilledTonalIconButton(onClick = onClick, modifier = size) {
                Icon(icon, contentDescription = description, modifier = Modifier.size(IconButtonDefaults.LargeIconSize))
            }
        }
        Text(
            text = label,
            modifier = Modifier.padding(top = 2.dp).widthIn(max = IconButtonDefaults.LargeButtonSize + 28.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Above this font scale the two round buttons become full-width buttons. */
private const val LARGE_TEXT_SCALE = 1.3f
