package io.github.tweeter042.alarmclock.feature.settings.reliability

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.CountdownStyle
import io.github.tweeter042.alarmclock.core.ui.time.CountdownText
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusIcon
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe

/**
 * "Test alarm": explains the test, shows the countdown while it is scheduled and the last result.
 */
@Composable
internal fun TestAlarmCard(
    test: TestAlarmState,
    lastTestOk: Boolean?,
    lastTestAt: Long?,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    AppCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            LeadingIcon(AppIcons.AlarmOn)
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                val title = stringResource(R.string.settings_test_title)
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
                TestStatusText(test)
                if (test is TestAlarmState.Idle && lastTestOk != null && lastTestAt != null) LastTestLine(lastTestOk, lastTestAt)
            }
        }
        Spacer(Modifier.padding(top = tokens.spacing.md))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm, Alignment.End)) {
            when (test) {
                is TestAlarmState.Scheduled -> AppButton(
                    text = stringResource(R.string.settings_test_cancel),
                    onClick = onCancel,
                    variant = AppButtonVariant.Text,
                    size = AppButtonSize.Small,
                )
                else -> AppButton(
                    text = stringResource(if (lastTestAt == null) R.string.settings_test_start else R.string.settings_test_again),
                    onClick = onStart,
                    enabled = test is TestAlarmState.Idle,
                    size = AppButtonSize.Small,
                    leadingIcon = AppIcons.Play,
                    modifier = Modifier.testTag(SettingsTestTags.TEST_ALARM_BUTTON),
                )
            }
        }
    }
}

@Composable
private fun TestStatusText(test: TestAlarmState) {
    val tokens = AppTheme.tokens
    val color = LocalContentColor.current.copy(alpha = 0.85f)
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when (test) {
        is TestAlarmState.Scheduled -> Row(live, verticalAlignment = Alignment.CenterVertically) {
            val prefix = stringResource(R.string.settings_test_rings_in)
            Text(prefix, style = tokens.typography.bodyMedium.thaiSafe(prefix), color = color)
            Spacer(Modifier.width(tokens.spacing.xs))
            CountdownText(targetAt = test.ringsAt, style = CountdownStyle.Digits, textStyle = tokens.typography.titleMedium, color = LocalContentColor.current)
        }
        is TestAlarmState.Ringing -> {
            val text = stringResource(R.string.settings_test_ringing)
            Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = color, modifier = live)
        }
        else -> {
            val text = stringResource(R.string.settings_test_body)
            Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = color)
        }
    }
}

@Composable
private fun LastTestLine(ok: Boolean, at: Long) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val now = rememberNow(60_000L)
    val zone = rememberZone()
    val text = stringResource(
        if (ok) R.string.settings_test_last_ok else R.string.settings_test_last_failed,
        formatters.time.dayAndTime(at, zone, now),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusIcon(if (ok) StatusTone.GOOD else StatusTone.ERROR, contentDescription = null, size = androidx.compose.ui.unit.Dp(18f))
        Spacer(Modifier.width(tokens.spacing.xs))
        Text(text, style = tokens.typography.bodySmall.thaiSafe(text), color = LocalContentColor.current)
    }
}

/** "Did it ring?" after a test alarm. Dismissing the dialog stores nothing. */
@Composable
internal fun TestResultDialog(test: TestAlarmState, onAnswer: (Boolean) -> Unit, onDismiss: () -> Unit) {
    if (test !is TestAlarmState.AskResult) return
    AppDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.settings_test_result_title),
        text = stringResource(if (test.observedRing) R.string.settings_test_result_body_seen else R.string.settings_test_result_body_unseen),
        icon = AppIcons.AlarmOn,
        confirmButton = {
            AppButton(text = stringResource(R.string.settings_test_result_yes), onClick = { onAnswer(true) }, size = AppButtonSize.Small)
        },
        dismissButton = {
            AppButton(text = stringResource(R.string.settings_test_result_no), onClick = { onAnswer(false) }, variant = AppButtonVariant.Secondary, size = AppButtonSize.Small)
        },
    )
}
