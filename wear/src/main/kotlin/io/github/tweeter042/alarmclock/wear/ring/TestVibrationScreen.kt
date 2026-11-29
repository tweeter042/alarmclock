package io.github.tweeter042.alarmclock.wear.ring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.ui.common.rotaryVerticalScroll

/**
 * The brief "Test vibration" screen while the watch buzzes for the phone's test: what it is in
 * the upper half, Stop in the lower half. No alarm rings; it closes by itself. [title] is the
 * phone's label ("Test alarm"); blank shows "Test vibration".
 */
@Composable
fun TestVibrationScreen(title: String, onStop: () -> Unit) {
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
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Vibration,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    text = title.ifBlank { stringResource(R.string.wear_ring_title_test) },
                    modifier = Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.wear_test_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                FilledTonalButton(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    icon = { Icon(Icons.Rounded.Stop, contentDescription = null) },
                    label = { Text(stringResource(R.string.wear_action_stop), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }
}
