package io.github.tweeter042.alarmclock.feature.settings.samsung

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe

/** The control at the end of a mock settings row. */
internal sealed interface MockControl {
    data class Switch(val on: Boolean) : MockControl
    data class Radio(val selected: Boolean) : MockControl
    data object Add : MockControl
    data object Chevron : MockControl
    data object None : MockControl
}

internal data class MockRow(val label: String, val control: MockControl, val highlighted: Boolean = false, val icon: ImageVector? = null)

/**
 * A themed miniature of the settings screen a step talks about, with the row to change
 * highlighted. Decorative: the numbered steps say the same for TalkBack.
 */
@Composable
internal fun StepIllustration(step: SamsungStep, modifier: Modifier = Modifier) {
    when (step) {
        SamsungStep.NOTIFICATIONS -> MockScreen(
            stringResource(R.string.settings_mock_notifications),
            listOf(
                MockRow(stringResource(R.string.settings_mock_allow_notifications), MockControl.Switch(true), highlighted = true),
                MockRow(stringResource(R.string.settings_mock_full_screen), MockControl.Switch(true), highlighted = true),
                MockRow(stringResource(R.string.settings_mock_categories), MockControl.Chevron),
            ),
            modifier,
        )
        SamsungStep.BATTERY -> MockScreen(
            stringResource(R.string.settings_mock_battery),
            listOf(
                MockRow(stringResource(R.string.settings_mock_unrestricted), MockControl.Radio(true), highlighted = true),
                MockRow(stringResource(R.string.settings_mock_optimised), MockControl.Radio(false)),
                MockRow(stringResource(R.string.settings_mock_restricted), MockControl.Radio(false)),
            ),
            modifier,
        )
        SamsungStep.NEVER_SLEEPING -> MockScreen(
            stringResource(R.string.settings_mock_background_limits),
            listOf(
                MockRow(stringResource(R.string.settings_mock_sleeping_apps), MockControl.Chevron),
                MockRow(stringResource(R.string.settings_mock_deep_sleeping_apps), MockControl.Chevron),
                MockRow(stringResource(R.string.settings_mock_never_sleeping_apps), MockControl.Add, highlighted = true),
            ),
            modifier,
        )
        SamsungStep.UNUSED_APPS_SLEEP -> MockScreen(
            stringResource(R.string.settings_mock_background_limits),
            listOf(
                MockRow(stringResource(R.string.settings_mock_put_unused_to_sleep), MockControl.Switch(false), highlighted = true),
                MockRow(stringResource(R.string.settings_mock_sleeping_apps), MockControl.Chevron),
                MockRow(stringResource(R.string.settings_mock_never_sleeping_apps), MockControl.Chevron),
            ),
            modifier,
        )
        SamsungStep.PAUSE_WHEN_UNUSED -> MockScreen(
            stringResource(R.string.settings_mock_app_info),
            listOf(
                MockRow(stringResource(R.string.settings_mock_battery), MockControl.Chevron),
                MockRow(stringResource(R.string.settings_mock_pause_unused), MockControl.Switch(false), highlighted = true),
            ),
            modifier,
        )
        SamsungStep.RECENTS_LOCK -> MockScreen(
            stringResource(R.string.settings_mock_recents),
            listOf(
                MockRow(stringResource(R.string.settings_mock_app_info), MockControl.None, icon = AppIcons.Info),
                MockRow(stringResource(R.string.settings_mock_split_screen), MockControl.None, icon = AppIcons.Grid),
                MockRow(stringResource(R.string.settings_mock_keep_open), MockControl.None, highlighted = true, icon = AppIcons.Lock),
            ),
            modifier,
        )
        SamsungStep.WATCH -> MockScreen(
            stringResource(R.string.settings_mock_watch),
            listOf(
                MockRow(stringResource(R.string.settings_mock_watch_vibrate), MockControl.Switch(true), icon = AppIcons.Vibration),
                MockRow(stringResource(R.string.settings_mock_watch_snooze), MockControl.None, highlighted = true, icon = AppIcons.Watch),
            ),
            modifier,
        )
        SamsungStep.AUTO_BLOCKER -> MockScreen(
            stringResource(R.string.settings_mock_security),
            listOf(
                MockRow(stringResource(R.string.settings_mock_auto_blocker), MockControl.Switch(false), highlighted = true, icon = AppIcons.Shield),
                MockRow(stringResource(R.string.settings_mock_reinstall), MockControl.Chevron, icon = AppIcons.Update),
            ),
            modifier,
        )
        SamsungStep.TEST_ALARM -> MockRingScreen(modifier)
    }
}

/** The frame of a miniature settings screen: a title and rows. */
@Composable
private fun MockScreen(title: String, rows: List<MockRow>, modifier: Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    AppCard(modifier = modifier.fillMaxWidth().clearAndSetSemantics { }, variant = AppCardVariant.Outlined) {
        Text(
            text = title,
            style = tokens.typography.titleMedium.thaiSafe(title),
            color = c.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = tokens.spacing.sm),
        )
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
            rows.forEach { MockRowView(it) }
        }
    }
}

@Composable
private fun MockRowView(row: MockRow) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val highlight = if (row.highlighted) {
        Modifier.themedContainer(tokens.shapes.medium, SolidColor(c.primaryContainer), ContainerBorder(2.dp, c.primary), ShadowSpec.None)
    } else {
        Modifier.themedContainer(tokens.shapes.medium, SolidColor(c.surfaceVariant.copy(alpha = 0.5f)), null, ShadowSpec.None)
    }
    val content = if (row.highlighted) c.onPrimaryContainer else c.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .then(highlight)
            .padding(horizontal = tokens.spacing.md, vertical = tokens.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (row.icon != null) {
            Icon(row.icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(tokens.spacing.md))
        }
        Text(row.label, style = tokens.typography.bodyMedium.thaiSafe(row.label), color = content, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(tokens.spacing.sm))
        when (val control = row.control) {
            is MockControl.Switch -> AppSwitch(checked = control.on, onCheckedChange = null)
            is MockControl.Radio -> AppRadioButton(selected = control.selected, onClick = null)
            MockControl.Add -> Box(
                Modifier.size(32.dp).themedContainer(tokens.shapes.iconContainer, SolidColor(c.primary), null, ShadowSpec.None),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Add, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(20.dp)) }
            MockControl.Chevron -> Icon(AppIcons.ChevronRight, contentDescription = null, tint = c.onSurfaceVariant)
            MockControl.None -> Unit
        }
    }
}

/** A miniature ring screen for the test-alarm step. */
@Composable
private fun MockRingScreen(modifier: Modifier) {
    val tokens = AppTheme.tokens
    AppCard(modifier = modifier.fillMaxWidth().clearAndSetSemantics { }, variant = AppCardVariant.Emphasis) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(AppIcons.AlarmOn, contentDescription = null, modifier = Modifier.size(40.dp))
            Spacer(Modifier.size(tokens.spacing.sm))
            val label = stringResource(R.string.settings_test_alarm_label)
            Text(label, style = tokens.typography.headlineSmall.thaiSafe(label))
            Spacer(Modifier.size(tokens.spacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
                AppButton(text = stringResource(R.string.settings_mock_snooze), onClick = {}, variant = AppButtonVariant.Secondary, size = AppButtonSize.Small)
                AppButton(text = stringResource(R.string.settings_mock_dismiss), onClick = {}, size = AppButtonSize.Small)
            }
        }
    }
}
