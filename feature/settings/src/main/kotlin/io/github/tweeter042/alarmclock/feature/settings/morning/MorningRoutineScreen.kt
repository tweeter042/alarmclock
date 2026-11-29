package io.github.tweeter042.alarmclock.feature.settings.morning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCheckbox
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.HelpText
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusIcon
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.rememberSheetCloser
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe

data class MorningRoutineActions(
    val onBack: () -> Unit = {},
    val onAdd: (String) -> Unit = {},
    val onRename: (MorningRoutineItem, String) -> Unit = { _, _ -> },
    val onToggle: (MorningRoutineItem, Boolean) -> Unit = { _, _ -> },
    val onDelete: (MorningRoutineItem) -> Unit = {},
    val onMove: (MorningRoutineItem, Int) -> Unit = { _, _ -> },
    val onRoutineEnabled: (Boolean) -> Unit = {},
    val onQuotesEnabled: (Boolean) -> Unit = {},
    val onSaveFeed: (String) -> Boolean = { true },
    val onTestFeed: (String) -> Unit = {},
    val onFeedEdited: () -> Unit = {},
)

/** Settings › Morning routine. */
@Composable
internal fun MorningRoutineScreen(state: MorningRoutineUiState, actions: MorningRoutineActions, snackbarHostState: SnackbarHostState? = null) {
    // null = no sheet, 0 = new item, otherwise the id of the item being edited.
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var feedUrl by rememberSaveable(state.loaded) { mutableStateOf(state.morning.newsFeedUrl) }
    SettingsScaffold(
        title = stringResource(R.string.settings_morning_title),
        onBack = actions.onBack,
        snackbarHostState = snackbarHostState,
        testTag = SettingsTestTags.MORNING_ROUTINE,
    ) {
        item(key = "routine") {
            SettingsGroup(title = stringResource(R.string.settings_morning_checklist), footer = stringResource(R.string.settings_morning_checklist_footer)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_morning_enabled),
                    summary = stringResource(R.string.settings_morning_enabled_summary),
                    checked = state.morning.routineEnabled,
                    onCheckedChange = actions.onRoutineEnabled,
                    icon = AppIcons.Checklist,
                )
                GroupDivider()
                if (state.items.isEmpty()) {
                    HelpText(stringResource(R.string.settings_morning_empty), Modifier.padding(vertical = AppTheme.spacing.sm))
                }
                state.items.forEachIndexed { index, item ->
                    RoutineRow(
                        item = item,
                        isFirst = index == 0,
                        isLast = index == state.items.lastIndex,
                        actions = actions,
                        onEdit = { editing = item.id },
                    )
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm), horizontalArrangement = Arrangement.End) {
                    AppButton(
                        text = stringResource(R.string.settings_morning_add),
                        onClick = { editing = 0L },
                        variant = AppButtonVariant.Tonal,
                        size = AppButtonSize.Small,
                        leadingIcon = AppIcons.Add,
                    )
                }
            }
        }
        item(key = "quotes") {
            SettingsGroup(title = stringResource(R.string.settings_morning_quotes)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_morning_quotes_enabled),
                    summary = stringResource(R.string.settings_morning_quotes_summary),
                    checked = state.morning.quotesEnabled,
                    onCheckedChange = actions.onQuotesEnabled,
                    icon = AppIcons.Quote,
                )
            }
        }
        item(key = "news") {
            SettingsGroup(title = stringResource(R.string.settings_morning_news), footer = stringResource(R.string.settings_morning_news_footer)) {
                Column(Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)) {
                    AppTextField(
                        value = feedUrl,
                        onValueChange = {
                            feedUrl = it
                            actions.onFeedEdited()
                        },
                        label = stringResource(R.string.settings_morning_feed_url),
                        placeholder = stringResource(R.string.settings_morning_feed_placeholder),
                        leadingIcon = AppIcons.Link,
                        errorText = if (state.feedTest == FeedTest.InvalidUrl) stringResource(R.string.settings_morning_feed_invalid) else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { actions.onSaveFeed(feedUrl) }),
                    )
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
                    ) {
                        AppButton(
                            text = stringResource(R.string.settings_morning_feed_test),
                            onClick = { actions.onTestFeed(feedUrl) },
                            enabled = feedUrl.isNotBlank() && state.feedTest != FeedTest.Running,
                            variant = AppButtonVariant.Secondary,
                            size = AppButtonSize.Small,
                            leadingIcon = AppIcons.News,
                        )
                        AppButton(
                            text = stringResource(R.string.settings_morning_feed_save),
                            onClick = { actions.onSaveFeed(feedUrl) },
                            enabled = feedUrl.trim() != state.morning.newsFeedUrl,
                            size = AppButtonSize.Small,
                        )
                    }
                    FeedTestResult(state.feedTest)
                }
            }
        }
    }
    editing?.let { id ->
        val item = state.items.firstOrNull { it.id == id }
        RoutineItemSheet(
            item = item,
            onSave = { text -> if (item == null) actions.onAdd(text) else actions.onRename(item, text) },
            onDelete = item?.let { { actions.onDelete(it) } },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun RoutineRow(item: MorningRoutineItem, isFirst: Boolean, isLast: Boolean, actions: MorningRoutineActions, onEdit: () -> Unit) {
    val tokens = AppTheme.tokens
    val moveUp = stringResource(R.string.settings_morning_move_up, item.text)
    val moveDown = stringResource(R.string.settings_morning_move_down, item.text)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = tokens.spacing.sm, end = tokens.spacing.xs)
            .semantics {
                customActions = buildList {
                    if (!isFirst) add(CustomAccessibilityAction(moveUp) { actions.onMove(item, -1); true })
                    if (!isLast) add(CustomAccessibilityAction(moveDown) { actions.onMove(item, 1); true })
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .toggleable(value = item.enabled, role = Role.Checkbox, onValueChange = { actions.onToggle(item, it) })
                .padding(horizontal = tokens.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppCheckbox(checked = item.enabled, onCheckedChange = null)
            Spacer(Modifier.width(tokens.spacing.md))
            Text(
                text = item.text,
                style = tokens.typography.bodyLarge.thaiSafe(item.text),
                color = if (item.enabled) tokens.colors.onSurface else tokens.colors.onSurfaceVariant,
            )
        }
        AppIconButton(icon = AppIcons.ExpandLess, contentDescription = moveUp, onClick = { actions.onMove(item, -1) }, enabled = !isFirst)
        AppIconButton(icon = AppIcons.ExpandMore, contentDescription = moveDown, onClick = { actions.onMove(item, 1) }, enabled = !isLast)
        AppIconButton(icon = AppIcons.Edit, contentDescription = stringResource(R.string.settings_morning_edit, item.text), onClick = onEdit)
    }
}

@Composable
private fun FeedTestResult(test: FeedTest?) {
    val tokens = AppTheme.tokens
    when (test) {
        null, FeedTest.InvalidUrl -> Unit
        FeedTest.Running -> AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
        FeedTest.Failed -> ResultLine(StatusTone.ERROR, stringResource(R.string.settings_morning_feed_failed))
        FeedTest.Empty -> ResultLine(StatusTone.WARNING, stringResource(R.string.settings_morning_feed_empty))
        is FeedTest.Headlines -> Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
            ResultLine(StatusTone.GOOD, stringResource(R.string.settings_morning_feed_ok))
            test.items.forEach { headline ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.News, contentDescription = null, tint = tokens.colors.onSurfaceVariant, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                    Spacer(Modifier.width(tokens.spacing.sm))
                    Text(headline.title, style = tokens.typography.bodyMedium.thaiSafe(headline.title), color = tokens.colors.onSurface, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun ResultLine(tone: StatusTone, text: String) {
    val tokens = AppTheme.tokens
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusIcon(tone, contentDescription = null, size = 20.dp)
        Spacer(Modifier.width(tokens.spacing.sm))
        Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = tokens.colors.onSurface)
    }
}

/** Add or edit a checklist item. */
@Composable
private fun RoutineItemSheet(item: MorningRoutineItem?, onSave: (String) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState)
    var text by rememberSaveable { mutableStateOf(item?.text.orEmpty()) }
    val valid = RoutineLogic.cleanText(text) != null
    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        title = stringResource(if (item == null) R.string.settings_morning_add_title else R.string.settings_morning_edit_title),
    ) {
        Column(Modifier.padding(horizontal = AppTheme.spacing.xl), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
            AppTextField(
                value = text,
                onValueChange = { if (it.length <= RoutineLogic.MAX_TEXT_LENGTH) text = it },
                label = stringResource(R.string.settings_morning_item_label),
                placeholder = stringResource(R.string.settings_morning_item_placeholder),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) close { onSave(text); onDismiss() } }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm, Alignment.End)) {
                if (onDelete != null) {
                    AppButton(
                        text = stringResource(R.string.settings_morning_delete),
                        onClick = { close { onDelete(); onDismiss() } },
                        variant = AppButtonVariant.Danger,
                        leadingIcon = AppIcons.Delete,
                    )
                    Spacer(Modifier.weight(1f))
                }
                AppButton(
                    text = stringResource(R.string.settings_morning_save),
                    onClick = { close { onSave(text); onDismiss() } },
                    enabled = valid,
                )
            }
        }
    }
}
