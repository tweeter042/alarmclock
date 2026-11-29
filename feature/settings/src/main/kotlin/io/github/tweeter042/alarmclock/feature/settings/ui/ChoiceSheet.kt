package io.github.tweeter042.alarmclock.feature.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.feature.settings.R
import kotlinx.coroutines.launch

/** One option of a [ChoiceSheet]: a label, an optional description (or live example) and its value. */
data class Choice<T>(
    val value: T,
    val label: String,
    val description: String? = null,
    val enabled: Boolean = true,
)

/**
 * Hides [sheetState] and then runs [then]: sheets call their callbacks after they have closed,
 * so the screen behind never changes under a closing sheet.
 */
@Composable
internal fun rememberSheetCloser(sheetState: SheetState): (then: () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    return { then -> scope.launch { sheetState.hide() }.invokeOnCompletion { then() } }
}

/**
 * A single-choice picker in a bottom sheet (One UI: pickers live in the reachable lower half).
 * Choosing an option closes the sheet, then calls [onSelect] and [onDismiss]. With
 * [closeOnSelect] = false the sheet stays open (e.g. to preview sounds) and a Done button closes it.
 */
@Composable
internal fun <T> ChoiceSheet(
    title: String,
    choices: List<Choice<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    footer: String? = null,
    closeOnSelect: Boolean = true,
    trailing: (@Composable (Choice<T>) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState)
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = title) {
        ChoiceList(
            choices = choices,
            selected = selected,
            onSelect = { value ->
                if (closeOnSelect) {
                    close {
                        onSelect(value)
                        onDismiss()
                    }
                } else {
                    onSelect(value)
                }
            },
            footer = footer,
            trailing = trailing,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (!closeOnSelect) {
            AppButton(
                text = stringResource(R.string.settings_done),
                onClick = { close(onDismiss) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppTheme.spacing.xl, vertical = AppTheme.spacing.sm),
            )
        }
    }
}

/** The options of a [ChoiceSheet] (also used inline). */
@Composable
internal fun <T> ChoiceList(
    choices: List<Choice<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    footer: String? = null,
    trailing: (@Composable (Choice<T>) -> Unit)? = null,
) {
    Column(modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
        choices.forEach { choice ->
            ChoiceRow(choice, selected = choice.value == selected, onClick = { onSelect(choice.value) }, trailing = trailing)
        }
        if (footer != null) HelpText(footer, Modifier.padding(horizontal = AppTheme.spacing.sm, vertical = AppTheme.spacing.sm))
    }
}

@Composable
internal fun <T> ChoiceRow(
    choice: Choice<T>,
    selected: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable (Choice<T>) -> Unit)? = null,
) {
    val tokens = AppTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, enabled = choice.enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppRadioButton(selected = selected, onClick = null, enabled = choice.enabled)
        Spacer(Modifier.width(tokens.spacing.lg))
        ChoiceTexts(choice, selected, Modifier.weight(1f))
        if (trailing != null) {
            Spacer(Modifier.width(tokens.spacing.sm))
            trailing(choice)
        }
    }
}

@Composable
private fun <T> ChoiceTexts(choice: Choice<T>, selected: Boolean, modifier: Modifier) {
    val tokens = AppTheme.tokens
    val alpha = if (choice.enabled) 1f else 0.45f
    Column(modifier) {
        Text(
            text = choice.label,
            style = tokens.typography.titleMedium.thaiSafe(choice.label),
            color = (if (selected) readableAccent() else tokens.colors.onSurface).copy(alpha = alpha),
        )
        val description = choice.description
        if (description != null) {
            Text(
                text = description,
                style = tokens.typography.bodyMedium.thaiSafe(description),
                color = tokens.colors.onSurfaceVariant.copy(alpha = alpha),
            )
        }
    }
}

/** Content padding for free-form sheet bodies. */
@Composable
internal fun SheetContent(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppTheme.spacing.xl),
        content = content,
    )
}
