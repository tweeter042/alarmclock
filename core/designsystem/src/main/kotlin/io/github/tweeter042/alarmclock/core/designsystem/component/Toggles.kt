package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tweeter042.alarmclock.core.designsystem.R
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.NavIndicator
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import java.time.DayOfWeek
import java.time.temporal.WeekFields

/** An assist chip: a compact action ("+5 min", "Weekdays"). */
@Composable
fun AppChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    ChipImpl(text = text, selected = false, onClick = onClick, modifier = modifier, leadingIcon = leadingIcon, enabled = enabled, role = Role.Button)
}

/** A filter chip that toggles [selected]; selected chips show a check (or theme equivalent). */
@Composable
fun AppFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    ChipImpl(text = text, selected = selected, onClick = onClick, modifier = modifier, leadingIcon = leadingIcon, enabled = enabled, role = Role.Checkbox, toggle = true)
}

@Composable
private fun ChipImpl(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    leadingIcon: ImageVector?,
    enabled: Boolean,
    role: Role,
    toggle: Boolean = false,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val traits = tokens.traits
    val haptics = rememberAppHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by rememberPressFraction(interaction, enabled)
    val outlinedControls = tokens.border.outlineFilledControls

    val fill: Color
    val content: Color
    val border: ContainerBorder?
    when {
        selected && traits.bracketedLabels -> { fill = c.primary; content = c.onPrimary; border = null }
        selected && traits.outlinedPrimary -> { fill = c.background; content = c.primary; border = ContainerBorder(1.5.dp, c.primary) }
        selected && outlinedControls -> { fill = c.accent; content = c.onAccent; border = filledControlBorder() }
        selected -> { fill = c.primaryContainer; content = c.onPrimaryContainer; border = ContainerBorder(1.dp, c.primary.copy(alpha = 0.6f)) }
        outlinedControls -> { fill = c.surface; content = c.onSurface; border = filledControlBorder() }
        traits.cardFill == CardFill.Frosted -> { fill = c.card; content = c.onSurface; border = ContainerBorder(1.dp, c.cardBorder) }
        else -> { fill = Color.Transparent; content = c.onSurface; border = ContainerBorder(1.dp, c.outline, dashed = traits.bracketedLabels) }
    }
    val label = text.let { if (traits.uppercaseLabels) it.uppercase(currentLocale) else it }
    val clickModifier = if (toggle) {
        Modifier.toggleable(
            value = selected,
            enabled = enabled,
            role = role,
            interactionSource = interaction,
            indication = LocalIndication.current,
            onValueChange = {
                haptics.toggle(it)
                onClick()
            },
        )
    } else {
        Modifier.clickable(interaction, LocalIndication.current, enabled = enabled, role = role, onClick = onClick)
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .themedContainer(
                tokens.shapes.chip,
                SolidColor(if (enabled) fill else fill.copy(alpha = fill.alpha * 0.5f)),
                border,
                if (enabled && (outlinedControls || selected && tokens.shadow is ShadowSpec.Glow)) tokens.smallShadow else ShadowSpec.None,
                traits.pressEffect,
                pressed,
            )
            .then(clickModifier)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val icon = when {
                selected && leadingIcon == null && !traits.bracketedLabels -> AppIcons.Check
                else -> leadingIcon
            }
            if (icon != null) {
                Icon(icon, null, tint = if (enabled) content else c.disabledContent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = tokens.typography.labelLarge.forText(label),
                color = if (enabled) content else c.disabledContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = tokens.typography.labelLarge.fontSize * 0.75f,
                    maxFontSize = tokens.typography.labelLarge.fontSize,
                    stepSize = 0.5.sp,
                ),
            )
        }
    }
}

/**
 * Seven day toggles (ISO days: 1 = Monday … 7 = Sunday) with localized short names.
 *
 * @param firstDayOfWeek ISO day shown first; 0 = the locale's first day (Sunday in Thailand).
 */
@Composable
fun DayOfWeekSelector(
    selectedDays: Set<Int>,
    onSelectedDaysChange: (Set<Int>) -> Unit,
    modifier: Modifier = Modifier,
    firstDayOfWeek: Int = 0,
    enabled: Boolean = true,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val haptics = rememberAppHaptics()
    val first = if (firstDayOfWeek in 1..7) firstDayOfWeek else WeekFields.of(currentLocale).firstDayOfWeek.value
    val days = (0 until 7).map { ((first - 1 + it) % 7) + 1 }
    val narrow = days.map { stringResource(dayNarrowRes(it)) }
    val full = days.map { stringResource(dayFullRes(it)) }
    val selectedText = stringResource(R.string.ds_selected)
    val notSelectedText = stringResource(R.string.ds_not_selected)
    // The letters grow with the text size only up to DayLetterMaxScale, as the bottom bar's labels do:
    // each toggle clips to its shape, and at 200 % the two-letter Thai days ("พฤ", "อา") would reach
    // past a circle of some 40-45 dp on a phone, cutting off ฤ's tail.
    val letterSize = with(LocalDensity.current) {
        minOf(DayLetterSize.toPx(), DayLetterSize.value.dp.toPx() * DayLetterMaxScale).toSp()
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        days.forEachIndexed { index, day ->
            val selected = day in selectedDays
            val interaction = remember { MutableInteractionSource() }
            val pressed by rememberPressFraction(interaction, enabled)
            val fill by animateColorAsState(
                when {
                    selected && tokens.traits.outlinedPrimary -> c.background
                    selected -> c.primary
                    tokens.border.outlineFilledControls -> c.surface
                    tokens.traits.cardFill == CardFill.Frosted -> c.card
                    tokens.traits.navIndicator == NavIndicator.Underline -> Color.Transparent
                    else -> c.surfaceVariant
                },
                tokens.motion.fade(),
                label = "dayFill",
            )
            val content = when {
                selected && tokens.traits.outlinedPrimary -> c.primary
                selected -> c.onPrimary
                tokens.traits.cardFill == CardFill.Frosted -> c.onSurface
                else -> c.onSurfaceVariant
            }
            val border = when {
                tokens.border.outlineFilledControls -> filledControlBorder()
                selected && tokens.traits.outlinedPrimary -> ContainerBorder(1.5.dp, c.primary)
                tokens.traits.navIndicator == NavIndicator.Underline && !selected -> ContainerBorder(1.dp, c.outline)
                tokens.traits.bracketedLabels && !selected -> ContainerBorder(1.dp, c.outline, dashed = true)
                else -> null
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f, matchHeightConstraintsFirst = false)
                    .heightIn(min = 40.dp)
                    .themedContainer(
                        tokens.shapes.dayToggle,
                        SolidColor(if (enabled) fill else fill.dim(0.4f)),
                        border,
                        ShadowSpec.None,
                        tokens.traits.pressEffect,
                        pressed,
                    )
                    .toggleable(
                        value = selected,
                        enabled = enabled,
                        role = Role.Checkbox,
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onValueChange = { on ->
                            haptics.toggle(on)
                            onSelectedDaysChange(if (on) selectedDays + day else selectedDays - day)
                        },
                    )
                    .semantics { contentDescription = full[index] + ", " + if (selected) selectedText else notSelectedText },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = narrow[index],
                    style = tokens.typography.labelLarge.forText(narrow[index]).copy(
                        fontWeight = if (selected) FontWeight.Bold else tokens.typography.labelLarge.fontWeight,
                        fontSize = letterSize,
                    ),
                    color = if (enabled) content else c.disabledContent,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Size of [DayOfWeekSelector]'s day letters at 100 % text. */
private val DayLetterSize = 15.sp

/** The day letters grow with the text size up to this factor of their 100 % size and no further. */
private const val DayLetterMaxScale = 1.3f

internal fun dayNarrowRes(isoDay: Int): Int = when (isoDay) {
    1 -> R.string.ds_day_narrow_1
    2 -> R.string.ds_day_narrow_2
    3 -> R.string.ds_day_narrow_3
    4 -> R.string.ds_day_narrow_4
    5 -> R.string.ds_day_narrow_5
    6 -> R.string.ds_day_narrow_6
    else -> R.string.ds_day_narrow_7
}

internal fun dayFullRes(isoDay: Int): Int = when (isoDay) {
    1 -> R.string.ds_day_full_1
    2 -> R.string.ds_day_full_2
    3 -> R.string.ds_day_full_3
    4 -> R.string.ds_day_full_4
    5 -> R.string.ds_day_full_5
    6 -> R.string.ds_day_full_6
    else -> R.string.ds_day_full_7
}

/** Localized full day name for an ISO day (1 = Monday). */
@Composable
fun dayOfWeekName(isoDay: Int): String = stringResource(dayFullRes(DayOfWeek.of(isoDay.coerceIn(1, 7)).value))
