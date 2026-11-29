package io.github.tweeter042.alarmclock.wear.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import io.github.tweeter042.alarmclock.wear.ui.format.ClockTime
import io.github.tweeter042.alarmclock.wear.ui.format.WatchText
import io.github.tweeter042.alarmclock.wear.ui.theme.LocalWearLook

/** [WatchText] for the current (localized) context. */
@Composable
fun rememberWatchText(): WatchText {
    val context = LocalContext.current
    val resources = LocalResources.current
    return remember(context, resources) { WatchText(context) }
}

/**
 * A big clock time in the theme's clock colour and face; the 12-hour marker is set smaller next
 * to it. Already display-sized, it grows at most [MAX_CLOCK_FONT_SCALE] with large text so it
 * still fits the round screen.
 */
@Composable
fun BigTime(time: ClockTime, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displayMedium) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_CLOCK_FONT_SCALE))) {
        BigTimeText(time, modifier, style)
    }
}

private const val MAX_CLOCK_FONT_SCALE = 1.15f

@Composable
private fun BigTimeText(time: ClockTime, modifier: Modifier, style: TextStyle) {
    val look = LocalWearLook.current
    Row(modifier = modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
        Text(
            text = time.time,
            style = style.copy(fontFamily = look.clockFont ?: style.fontFamily),
            color = look.clockDigit,
            maxLines = 1,
        )
        time.marker?.let { marker ->
            Text(
                text = marker,
                style = MaterialTheme.typography.labelMedium,
                color = look.clockDigit,
                maxLines = 1,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
        }
    }
}

/** A read-only line of information: a small title above its value, centred for the round screen. */
@Composable
fun InfoRow(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Centered secondary text block (empty states, hints). */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 22.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** Vertical scrolling that also follows the watch's rotating bezel / crown. */
@Composable
fun Modifier.rotaryVerticalScroll(state: ScrollState): Modifier {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    return rotaryScrollable(behavior = RotaryScrollableDefaults.behavior(state), focusRequester = focusRequester).verticalScroll(state)
}
