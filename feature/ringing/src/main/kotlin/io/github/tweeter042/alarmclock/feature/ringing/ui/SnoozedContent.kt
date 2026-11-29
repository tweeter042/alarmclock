package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.CountdownStyle
import io.github.tweeter042.alarmclock.core.ui.time.CountdownText
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.ringing.R
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState

/**
 * A snoozed alarm: when it rings again. Right after a snooze this is a short confirmation (the
 * screen then closes by itself); opened from the "Snoozed" notification it offers "Dismiss now".
 */
@Composable
internal fun SnoozedContent(state: RingUiState.Snoozed, actions: RingActions, modifier: Modifier = Modifier) {
    val f = rememberUiFormatters()
    val zone = rememberZone()
    val title = stringResource(R.string.ring_snoozed_title)
    val until = stringResource(R.string.ring_snoozed_until, f.time.time(state.until, zone))
    val ringId = state.header.ringId

    RingLayout(
        paneTitle = "$title. $until",
        modifier = modifier,
        animatedBackground = false,
        top = {
            Icon(AppIcons.Snooze, contentDescription = null, tint = AppTheme.colors.primary, modifier = Modifier.size(56.dp))
            RingTitle(title)
            RingSubtitle(until)
            CountdownText(
                targetAt = state.until,
                style = CountdownStyle.Relative,
                textStyle = AppTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                color = AppTheme.colors.onSurfaceVariant,
                capitalize = true,
                modifier = Modifier.fillMaxWidth(),
            )
            RingCaption(ringTitle(state.header))
            if (state.snoozeCount > 0) RingCaption(countString(R.plurals.ring_snoozed_count, state.snoozeCount))
        },
        actions = {
            if (!state.confirmation) {
                AppButton(
                    text = if (state.dismissStartsMission) {
                        pluralStringResource(R.plurals.ring_start_missions, 1)
                    } else {
                        stringResource(R.string.ring_snoozed_dismiss)
                    },
                    onClick = { actions.dismiss(ringId) },
                    variant = AppButtonVariant.Primary,
                    size = AppButtonSize.Large,
                    leadingIcon = if (state.dismissStartsMission) AppIcons.Mission else AppIcons.AlarmOff,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            AppButton(
                text = stringResource(if (state.confirmation) R.string.ring_close else R.string.ring_snoozed_keep),
                onClick = actions.close,
                variant = AppButtonVariant.Secondary,
                size = AppButtonSize.Large,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}
