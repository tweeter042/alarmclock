package io.github.tweeter042.alarmclock.feature.alarms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.list.rememberSheetCloser
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupOrdering

/**
 * Picks a group (or none) and can create a new one. Used to move selected alarms and to choose an
 * alarm's group in the editor.
 *
 * @param alarmCounts alarms per group id, shown under each group (null = not shown).
 * @param selectedId the current group (null = none); [showSelection] false hides the radio state
 *   (moving several alarms that may be in different groups).
 */
@Composable
internal fun GroupChooserSheet(
    title: String,
    groups: List<AlarmGroup>,
    alarmCounts: Map<Long, Int>?,
    selectedId: Long?,
    showSelection: Boolean,
    noneLabel: String,
    newGroupLabel: String,
    createLabel: String,
    onDismiss: () -> Unit,
    onPick: (AlarmGroup?) -> Unit,
    onCreate: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberSheetCloser(sheetState, onDismiss)
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, title = title) {
        GroupChooserContent(
            groups = groups,
            alarmCounts = alarmCounts,
            selectedId = selectedId,
            showSelection = showSelection,
            noneLabel = noneLabel,
            newGroupLabel = newGroupLabel,
            createLabel = createLabel,
            onPick = { group -> close { onPick(group) } },
            onCreate = { name -> close { onCreate(name) } },
        )
    }
}

/** The body of [GroupChooserSheet] (also rendered on its own in screenshot tests). */
@Composable
internal fun GroupChooserContent(
    groups: List<AlarmGroup>,
    alarmCounts: Map<Long, Int>?,
    selectedId: Long?,
    showSelection: Boolean,
    noneLabel: String,
    newGroupLabel: String,
    createLabel: String,
    onPick: (AlarmGroup?) -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    Column(Modifier.verticalScroll(rememberScrollState())) {
        // Choosing (editor): radio buttons and the group colour at the end. Moving several alarms
        // (no current choice): each row is an action, led by the group's colour.
        val noneSelected = showSelection && selectedId == null
        AppListItem(
            headline = noneLabel,
            leading = if (showSelection) {
                { AppRadioButton(selected = noneSelected, onClick = null) }
            } else {
                { LeadingIcon(AppIcons.List) }
            },
            onClick = { onPick(null) },
            modifier = if (showSelection) Modifier.semantics { selected = noneSelected } else Modifier,
        )
        groups.forEach { group ->
            val count = alarmCounts?.get(group.id) ?: 0
            val isSelected = showSelection && selectedId == group.id
            AppListItem(
                headline = group.name,
                supporting = if (alarmCounts != null) formatters.time.localize(pluralStringResource(R.plurals.alarms_group_count, count, count)) else null,
                leading = if (showSelection) {
                    { AppRadioButton(selected = isSelected, onClick = null) }
                } else {
                    { GroupSwatch(group.colorIndex, Modifier.size(40.dp), dotSize = 18.dp) }
                },
                trailing = if (showSelection) {
                    { GroupSwatch(group.colorIndex, dotSize = 12.dp) }
                } else {
                    null
                },
                onClick = { onPick(group) },
                modifier = if (showSelection) Modifier.semantics { selected = isSelected } else Modifier,
            )
        }
        AppDivider(Modifier.padding(vertical = tokens.spacing.sm))
        Column(Modifier.padding(horizontal = tokens.spacing.xl), verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            val clean = GroupOrdering.cleanName(name)
            AppTextField(
                value = name,
                onValueChange = { name = it.take(GroupOrdering.NAME_MAX_LENGTH) },
                label = newGroupLabel,
                placeholder = stringResource(R.string.alarms_groups_name_placeholder),
                leadingIcon = AppIcons.Folder,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (clean != null) onCreate(clean) }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                AppButton(
                    text = createLabel,
                    onClick = { if (clean != null) onCreate(clean) },
                    enabled = clean != null,
                    leadingIcon = AppIcons.Add,
                )
            }
            Spacer(Modifier.height(tokens.spacing.sm))
        }
    }
}

/** A group's colour as a dot of [dotSize], centred in [modifier]'s bounds (decorative). */
@Composable
internal fun GroupSwatch(colorIndex: Int, modifier: Modifier = Modifier, dotSize: Dp = 12.dp) {
    val tokens = AppTheme.tokens
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(dotSize)
                .clip(tokens.shapes.badge)
                .background(groupColor(colorIndex)),
        )
    }
}
