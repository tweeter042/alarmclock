package io.github.tweeter042.alarmclock.wear.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
 * to it.
 */
@Composable
fun BigTime(time: ClockTime, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displayMedium) {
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

/** A read-only line of information on a container (title above, value below). */
@Composable
fun InfoRow(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** Centered secondary text block (empty states, hints). */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
