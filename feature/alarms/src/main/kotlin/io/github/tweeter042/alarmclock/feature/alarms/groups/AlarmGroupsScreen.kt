package io.github.tweeter042.alarmclock.feature.alarms.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSwitch
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsTestTags
import io.github.tweeter042.alarmclock.feature.alarms.list.rememberSheetCloser
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupOrdering
import io.github.tweeter042.alarmclock.feature.alarms.ui.groupColor
import io.github.tweeter042.alarmclock.feature.alarms.ui.thaiSafe
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** Callbacks of [AlarmGroupsScreen]. */
internal class GroupsActions(
    val onBack: () -> Unit = {},
    val onCreate: () -> Unit = {},
    val onEdit: (AlarmGroup) -> Unit = {},
    val onDelete: (AlarmGroup) -> Unit = {},
    val onToggle: (AlarmGroup, Boolean) -> Unit = { _, _ -> },
    val onMove: (AlarmGroup, Int) -> Unit = { _, _ -> },
)

/** Groups: one card per group with its switch, alarm count, reorder, edit and delete. */
@Composable
internal fun AlarmGroupsScreen(state: GroupsUiState, actions: GroupsActions, snackbarHostState: SnackbarHostState) {
    AppScaffold(
        title = stringResource(R.string.alarms_groups_title),
        subtitle = stringResource(R.string.alarms_groups_subtitle),
        navigationIcon = { AppBackButton(onClick = actions.onBack) },
        floatingActionButton = {
            if (state.rows.isNotEmpty()) {
                AppFab(icon = AppIcons.Add, contentDescription = stringResource(R.string.alarms_groups_create), onClick = actions.onCreate)
            }
        },
        snackbarHostState = snackbarHostState,
        modifier = Modifier.testTag(AlarmsTestTags.GROUPS),
    ) { padding ->
        val spacing = AppTheme.spacing
        when {
            !state.loaded -> Box(Modifier.fillMaxSize().padding(padding)) { LoadingState() }
            state.rows.isEmpty() -> LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item {
                    EmptyState(
                        icon = AppIcons.Folder,
                        title = stringResource(R.string.alarms_groups_empty_title),
                        body = stringResource(R.string.alarms_groups_empty_body),
                        actionLabel = stringResource(R.string.alarms_groups_create),
                        onAction = actions.onCreate,
                    )
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = spacing.screen,
                    end = spacing.screen,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.gutter),
            ) {
                itemsIndexed(state.rows, key = { _, row -> row.group.id }) { index, row ->
                    GroupCard(
                        row = row,
                        canMoveUp = index > 0,
                        canMoveDown = index < state.rows.lastIndex,
                        actions = actions,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupCard(row: GroupRow, canMoveUp: Boolean, canMoveDown: Boolean, actions: GroupsActions, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val group = row.group
    val formatters = rememberUiFormatters()
    val count = pluralStringResource(R.plurals.alarms_group_count, row.alarmCount, row.alarmCount)
    val status = if (group.enabled) {
        if (row.alarmCount > 0) "$count · ${stringResource(R.string.alarms_groups_on_count, row.enabledCount)}" else count
    } else {
        "$count · ${stringResource(R.string.alarms_group_off)}"
    }
    AppCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = tokens.spacing.lg, end = tokens.spacing.xs, top = tokens.spacing.md, bottom = tokens.spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(14.dp)
                    .clip(tokens.shapes.badge)
                    .background(groupColor(group.colorIndex)),
            )
            Spacer(Modifier.width(tokens.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = tokens.typography.titleMedium.thaiSafe(group.name),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatters.time.localize(status),
                    style = tokens.typography.bodyMedium,
                    color = tokens.colors.onSurfaceVariant,
                )
            }
            val switchLabel = stringResource(R.string.alarms_group_switch, group.name)
            AppSwitch(
                checked = group.enabled,
                onCheckedChange = { actions.onToggle(group, it) },
                modifier = Modifier.padding(end = tokens.spacing.sm).semantics { contentDescription = switchLabel },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            AppIconButton(AppIcons.ExpandLess, stringResource(R.string.alarms_groups_move_up, group.name), { actions.onMove(group, -1) }, enabled = canMoveUp)
            AppIconButton(AppIcons.ExpandMore, stringResource(R.string.alarms_groups_move_down, group.name), { actions.onMove(group, 1) }, enabled = canMoveDown)
            AppIconButton(AppIcons.Edit, stringResource(R.string.alarms_groups_rename, group.name), { actions.onEdit(group) })
            AppIconButton(AppIcons.Delete, stringResource(R.string.alarms_groups_delete, group.name), { actions.onDelete(group) })
        }
    }
}

/** Create or edit a group in a bottom sheet: its name and colour, Save in reach of the thumb. */
@Composable
internal fun GroupEditSheet(
    isNew: Boolean,
    name: String,
    colorIndex: Int,
    onNameChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState, onDismiss)
    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        title = stringResource(if (isNew) R.string.alarms_groups_new else R.string.alarms_groups_edit),
    ) {
        GroupEditContent(
            name = name,
            colorIndex = colorIndex,
            onNameChange = onNameChange,
            onColorChange = onColorChange,
            onSave = { close(onSave) },
            onCancel = { close {} },
        )
    }
}

/** The body of [GroupEditSheet] (also rendered on its own in screenshot tests). */
@Composable
internal fun GroupEditContent(
    name: String,
    colorIndex: Int,
    onNameChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val valid = GroupOrdering.cleanName(name) != null
    // Check marks in whichever of the page colours stands out on the swatch.
    val darkInk = if (c.onBackground.luminance() < c.background.luminance()) c.onBackground else c.background
    val lightInk = if (darkInk == c.onBackground) c.background else c.onBackground
    Column(Modifier.padding(horizontal = tokens.spacing.xl)) {
        AppTextField(
            value = name,
            onValueChange = { onNameChange(it.take(GroupOrdering.NAME_MAX_LENGTH)) },
            label = stringResource(R.string.alarms_groups_name),
            placeholder = stringResource(R.string.alarms_groups_name_placeholder),
            leadingIcon = AppIcons.Folder,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (valid) onSave() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.alarms_groups_color),
            style = tokens.typography.labelLarge,
            color = c.onSurfaceVariant,
            modifier = Modifier.padding(top = tokens.spacing.lg, bottom = tokens.spacing.sm),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            repeat(GroupOrdering.COLOR_COUNT) { index ->
                val color = groupColor(index)
                val selected = index == colorIndex
                val description = stringResource(R.string.alarms_groups_color_n, index + 1)
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(tokens.shapes.badge)
                        .background(color)
                        .then(if (selected) Modifier.border(3.dp, c.onSurface, tokens.shapes.badge) else Modifier)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onColorChange(index) })
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(AppIcons.Check, contentDescription = null, tint = if (color.luminance() > 0.45f) darkInk else lightInk)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = tokens.spacing.xl, bottom = tokens.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        ) {
            AppButton(
                text = stringResource(DsR.string.ds_cancel),
                onClick = onCancel,
                variant = AppButtonVariant.Secondary,
                size = AppButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
            AppButton(
                text = stringResource(R.string.alarms_groups_save),
                onClick = onSave,
                enabled = valid,
                size = AppButtonSize.Large,
                leadingIcon = AppIcons.Check,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
