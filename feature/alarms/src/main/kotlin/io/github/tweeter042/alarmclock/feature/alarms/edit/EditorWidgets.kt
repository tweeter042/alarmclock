package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFilterChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorIssue
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.model.IssueSeverity
import io.github.tweeter042.alarmclock.feature.alarms.ui.icon
import io.github.tweeter042.alarmclock.feature.alarms.ui.messageRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.thaiSafe
import io.github.tweeter042.alarmclock.feature.alarms.ui.titleRes
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.font.FontWeight
import io.github.tweeter042.alarmclock.feature.alarms.ui.rememberWidestText
import androidx.compose.ui.platform.LocalConfiguration

/**
 * A collapsible editor section: a themed card whose header (icon, title, and the current values
 * as a summary while collapsed) toggles the content. Problems are listed at the top of the
 * content; an error also marks the header so it is visible while collapsed.
 */
@Composable
internal fun EditorSectionCard(
    section: EditorSection,
    summary: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    issues: List<EditorIssue>,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = AppTheme.tokens
    val motion = tokens.motion
    val title = stringResource(section.titleRes())
    val stateText = stringResource(if (expanded) R.string.alarms_state_expanded else R.string.alarms_state_collapsed)
    val hasError = issues.any { it.severity == IssueSeverity.ERROR }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, motion.spec(), label = "chevron")
    AppCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = tokens.spacing.xs)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics {
                    heading()
                    stateDescription = stateText
                }
                .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeadingIcon(section.icon())
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f)) {
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = tokens.colors.onSurface)
                if (!expanded && summary != null) {
                    Text(
                        text = summary,
                        style = tokens.typography.bodyMedium.thaiSafe(summary),
                        color = readableAccent(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hasError) {
                Icon(AppIcons.Error, contentDescription = null, tint = tokens.colors.error, modifier = Modifier.padding(horizontal = 4.dp))
            }
            Icon(
                imageVector = AppIcons.ExpandMore,
                contentDescription = null,
                tint = tokens.colors.onSurfaceVariant,
                modifier = Modifier.rotate(rotation),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(motion.spec()) + fadeIn(motion.fade()),
            exit = shrinkVertically(motion.spec()) + fadeOut(motion.fade()),
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = tokens.spacing.sm)) {
                IssueLines(issues)
                content()
            }
        }
    }
}

/** Problems of a section, errors in the theme's error colour. */
@Composable
internal fun IssueLines(issues: List<EditorIssue>, modifier: Modifier = Modifier) {
    if (issues.isEmpty()) return
    val tokens = AppTheme.tokens
    Column(modifier.padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.xs), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        issues.forEach { issue ->
            val error = issue.severity == IssueSeverity.ERROR
            val color = if (error) tokens.colors.error else tokens.colors.onSurfaceVariant
            val text = stringResource(issue.messageRes())
            val spoken = stringResource(R.string.alarms_problem, text)
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.clearAndSetSemantics { contentDescription = if (error) spoken else text },
            ) {
                Icon(if (error) AppIcons.Error else AppIcons.Info, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(tokens.spacing.sm))
                Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = color)
            }
        }
    }
}

/** A small label above a control inside a section. */
@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    Text(
        text = text,
        style = tokens.typography.labelLarge.thaiSafe(text),
        color = tokens.colors.onSurfaceVariant,
        modifier = modifier.padding(start = tokens.spacing.lg, end = tokens.spacing.lg, top = tokens.spacing.md, bottom = tokens.spacing.xs),
    )
}

/** Supporting text under a control. */
@Composable
internal fun HelpText(text: String, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    Text(
        text = text,
        style = tokens.typography.bodySmall.thaiSafe(text),
        color = tokens.colors.onSurfaceVariant,
        modifier = modifier.padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.xs),
    )
}

/**
 * An integer slider with a label and a formatted value. [valueLabel] is composable (it may read
 * string resources); the slider is controlled, so the label always describes [value].
 */
@Composable
internal fun IntSlider(
    label: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    valueLabel: @Composable (Int) -> String,
    modifier: Modifier = Modifier,
    step: Int = 1,
    enabled: Boolean = true,
) {
    val count = (range.last - range.first) / step
    val current = value.coerceIn(range)
    val currentLabel = valueLabel(current)
    AppSlider(
        value = current.toFloat(),
        onValueChange = { raw ->
            val snapped = (range.first + ((raw - range.first) / step).roundToInt() * step).coerceIn(range)
            if (snapped != value) onValueChange(snapped)
        },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (count - 1).coerceAtLeast(0),
        label = label,
        valueLabel = { currentLabel },
        enabled = enabled,
        modifier = modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.xs),
    )
}

/** Choices as filter chips (wrapping). */
@Composable
internal fun <T> ChipChoice(
    options: List<T>,
    selected: (T) -> Boolean,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AppTheme.spacing
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        options.forEach { option -> AppFilterChip(text = label(option), selected = selected(option), onClick = { onSelect(option) }) }
    }
}

/**
 * A labelled segmented control (2–3 short options). Segments are equally wide and one line high,
 * so when a label would not fit (large text, Thai) the options are shown as wrapping chips.
 */
@Composable
internal fun <T> SegmentedChoice(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = AppTheme.tokens
    val labels = options.map { optionLabel(it) }
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    Column(modifier.fillMaxWidth()) {
        FieldLabel(label)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.xs)) {
            // As the segments draw them: bold when selected, upper case in some themes.
            val shown = if (tokens.traits.uppercaseLabels) labels.map { it.uppercase(LocalConfiguration.current.locales[0]) } else labels
            val widest = rememberWidestText(shown, tokens.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            val segment = maxWidth / labels.size.coerceAtLeast(1) - SEGMENT_INSETS
            if (widest <= segment) {
                AppSegmentedButtons(
                    options = labels,
                    selectedIndex = selectedIndex,
                    onSelect = { onSelect(options[it]) },
                    enabled = enabled,
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
                    labels.forEachIndexed { index, text ->
                        AppFilterChip(
                            text = text,
                            selected = index == selectedIndex,
                            onClick = { if (index != selectedIndex) onSelect(options[index]) },
                            enabled = enabled,
                        )
                    }
                }
            }
        }
    }
}

/** Room a segment keeps around its label (selection inset and label padding on both sides). */
private val SEGMENT_INSETS = 24.dp

/** A radio list row with an explanation (snooze styles, watch modes). */
@Composable
internal fun RadioRow(title: String, description: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AppListItem(
        headline = title,
        supporting = description,
        leading = { AppRadioButton(selected = selected, onClick = null) },
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
    )
}

/**
 * A wake-up helper inside the helpers section: a switch row, and its options while it is on.
 */
@Composable
internal fun HelperBlock(
    title: String,
    summary: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motion = AppTheme.motion
    if (showDivider) AppDivider(Modifier.padding(horizontal = AppTheme.spacing.lg))
    SettingsSwitchRow(title = title, checked = checked, onCheckedChange = onCheckedChange, summary = summary, icon = icon)
    AnimatedVisibility(
        visible = checked,
        enter = expandVertically(motion.spec()) + fadeIn(motion.fade()),
        exit = shrinkVertically(motion.spec()) + fadeOut(motion.fade()),
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = AppTheme.spacing.sm)) { content() }
    }
}
