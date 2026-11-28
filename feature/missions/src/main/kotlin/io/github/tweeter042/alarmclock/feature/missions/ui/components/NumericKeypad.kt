package io.github.tweeter042.alarmclock.feature.missions.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.sharp.Backspace
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.IconStyle
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.missions.R

/**
 * The math mission's keypad (no system keyboard): 1–9, backspace (long-press clears), 0 and
 * a submit key. Digit labels follow the user's numeral setting (๐–๙ with Thai numerals).
 */
@Composable
internal fun NumericKeypad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    submitEnabled: Boolean,
    backspaceEnabled: Boolean,
    modifier: Modifier = Modifier,
    keySize: AppButtonSize = AppButtonSize.Large,
) {
    val spacing = AppTheme.spacing
    val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        rows.forEach { row ->
            KeyRow {
                row.forEach { digit -> DigitKey(digit, keySize, Modifier.weight(1f)) { onDigit(digit) } }
            }
        }
        KeyRow {
            BackspaceKey(backspaceEnabled, keySize, onBackspace, onClear, Modifier.weight(1f))
            DigitKey('0', keySize, Modifier.weight(1f)) { onDigit('0') }
            AppButton(
                text = stringResource(R.string.mission_math_submit),
                onClick = onSubmit,
                enabled = submitEnabled,
                variant = AppButtonVariant.Primary,
                size = keySize,
                // With very large text the check mark would push the label off the key.
                leadingIcon = if (LocalDensity.current.fontScale < LARGE_FONT_SCALE) AppIcons.Check else null,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm), content = content)
}

@Composable
private fun DigitKey(digit: Char, size: AppButtonSize, modifier: Modifier, onClick: () -> Unit) {
    val formatters = rememberUiFormatters()
    AppButton(
        text = formatters.time.localize(digit.toString()),
        onClick = onClick,
        variant = AppButtonVariant.Tonal,
        size = size,
        modifier = modifier,
    )
}

@Composable
private fun BackspaceKey(enabled: Boolean, size: AppButtonSize, onDelete: () -> Unit, onClear: () -> Unit, modifier: Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val haptics = rememberAppHaptics()
    val interaction = remember { MutableInteractionSource() }
    val deleteLabel = stringResource(R.string.mission_math_backspace)
    val clearLabel = stringResource(R.string.mission_math_clear)
    val border = if (tokens.border.isVisible) ContainerBorder(tokens.border.width, tokens.border.color) else ContainerBorder(1.dp, c.outline)
    val effective = if (tokens.largeButtons) AppButtonSize.entries[(size.ordinal + 1).coerceAtMost(AppButtonSize.entries.lastIndex)] else size
    Box(
        modifier = modifier
            .height(effective.height)
            .themedContainer(tokens.shapes.button, null, border, ShadowSpec.None)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = deleteLabel,
                onLongClickLabel = clearLabel,
                onLongClick = {
                    haptics.longPress()
                    onClear()
                },
                onClick = onDelete,
            )
            .semantics { contentDescription = deleteLabel },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = backspaceIcon(tokens.iconStyle),
            contentDescription = null,
            tint = if (enabled) c.onSurface else c.disabledContent,
            modifier = Modifier.size(effective.iconSize + 4.dp),
        )
    }
}

private fun backspaceIcon(style: IconStyle): ImageVector = when (style) {
    IconStyle.Filled -> Icons.AutoMirrored.Filled.Backspace
    IconStyle.Rounded -> Icons.AutoMirrored.Rounded.Backspace
    IconStyle.Outlined -> Icons.AutoMirrored.Outlined.Backspace
    IconStyle.Sharp -> Icons.AutoMirrored.Sharp.Backspace
}

/** From this font scale on, the submit key shows only its label. */
private const val LARGE_FONT_SCALE = 1.5f
