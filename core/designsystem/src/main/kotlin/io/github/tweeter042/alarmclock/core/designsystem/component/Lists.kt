package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.theme.HeaderDecor
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.theme.ThemeTokens
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics

/**
 * A list row: optional leading icon (in a themed container, [leadingIconTone] Danger for
 * destructive rows) or custom [leading] slot, headline, supporting text and a [trailing] slot.
 * Clickable when [onClick] is set.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppListItem(
    headline: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    overline: String? = null,
    leadingIcon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    supportingColor: Color = Color.Unspecified,
    leadingIconTone: LeadingIconTone = LeadingIconTone.Default,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val interaction = remember { MutableInteractionSource() }
    val clickable = if (onClick != null) {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onLongClick = onLongClick,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    ListRowLayout(
        modifier = modifier.then(clickable),
        headline = headline,
        supporting = supporting,
        overline = overline,
        leadingIcon = leadingIcon,
        leading = leading,
        trailing = trailing,
        enabled = enabled,
        supportingColor = if (supportingColor == Color.Unspecified) c.onSurfaceVariant else supportingColor,
        leadingIconTone = leadingIconTone,
    )
}

@Composable
private fun ListRowLayout(
    modifier: Modifier,
    headline: String,
    supporting: String?,
    overline: String?,
    leadingIcon: ImageVector?,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    enabled: Boolean,
    supportingColor: Color,
    leadingIconTone: LeadingIconTone = LeadingIconTone.Default,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val content = LocalContentColor.current.let { if (it == Color.Unspecified) c.onSurface else it }
    val alpha = if (enabled) 1f else 0.45f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (supporting != null) 64.dp else 56.dp)
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.listItem),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leading != null -> {
                leading()
                Spacer(Modifier.width(tokens.spacing.lg))
            }
            leadingIcon != null -> {
                LeadingIcon(leadingIcon, enabled, tone = leadingIconTone)
                Spacer(Modifier.width(tokens.spacing.lg))
            }
        }
        Column(Modifier.weight(1f)) {
            if (overline != null) {
                Text(
                    text = overline.let { if (tokens.traits.uppercaseLabels) it.uppercase(LocalConfiguration.current.locales[0]) else it },
                    style = tokens.typography.labelMedium.forText(overline),
                    color = c.onSurfaceVariant.dim(alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = headline,
                style = tokens.typography.titleMedium.forText(headline),
                color = content.dim(alpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = tokens.typography.bodyMedium.forText(supporting),
                    color = supportingColor.copy(alpha = supportingColor.alpha * alpha),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(tokens.spacing.md))
            trailing()
        }
    }
}

/** Colour role of a [LeadingIcon]. */
enum class LeadingIconTone {
    /** The theme's regular icon tile. */
    Default,

    /** Destructive rows (delete, reset, remove): an error-coloured tile and a readable icon on it. */
    Danger,
}

/**
 * The themed icon container used in list rows and settings. [tone] picks a readable tile and icon
 * pair for the theme (use [LeadingIconTone.Danger] for destructive rows rather than an error
 * [tint], which can vanish on some themes' tiles). [tint] still overrides the icon colour.
 */
@Composable
fun LeadingIcon(
    icon: ImageVector,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
    tone: LeadingIconTone = LeadingIconTone.Default,
) {
    val tokens = AppTheme.tokens
    val colors = leadingIconColors(tokens, tone)
    val iconTint = when {
        !enabled -> tokens.colors.disabledContent
        tint != Color.Unspecified -> tint
        else -> colors.icon
    }
    val containerModifier = when (colors.container) {
        LeadingIconContainer.None -> Modifier
        LeadingIconContainer.Outlined -> Modifier.themedContainer(tokens.shapes.iconContainer, null, colors.border, ShadowSpec.None)
        LeadingIconContainer.Filled -> Modifier.themedContainer(tokens.shapes.iconContainer, SolidColor(colors.fill), colors.border, ShadowSpec.None)
    }
    val plain = colors.container == LeadingIconContainer.None
    Box(Modifier.size(40.dp).then(containerModifier), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(if (plain) 26.dp else 22.dp))
    }
}

/** How a [LeadingIcon] is contained: bare icon (Terminal, Paper), outlined tile (AMOLED) or filled tile. */
internal enum class LeadingIconContainer { None, Outlined, Filled }

/** Tile and icon colours of a [LeadingIcon]; [fill] is meaningful for filled tiles only. */
internal data class LeadingIconColors(
    val container: LeadingIconContainer,
    val fill: Color,
    val border: ContainerBorder?,
    val icon: Color,
)

/**
 * The [LeadingIcon] colours of [tone] in a theme. Danger icons reach 4.5:1 against their tile (or,
 * without a tile, against the cards and the page they sit on).
 */
internal fun leadingIconColors(tokens: ThemeTokens, tone: LeadingIconTone): LeadingIconColors {
    val c = tokens.colors
    val plain = tokens.traits.bracketedLabels || tokens.traits.headerDecor == HeaderDecor.Masthead
    val outlined = tokens.traits.cardFill == CardFill.Outline
    val filledControls = tokens.border.outlineFilledControls
    val tileBorder = if (filledControls) ContainerBorder(maxOf(tokens.border.width - 0.5.dp, 1.5.dp), tokens.border.color) else null
    return when (tone) {
        LeadingIconTone.Default -> when {
            plain -> LeadingIconColors(LeadingIconContainer.None, Color.Transparent, null, c.primary)
            outlined -> LeadingIconColors(LeadingIconContainer.Outlined, Color.Transparent, ContainerBorder(1.dp, c.outline), c.primary)
            filledControls -> LeadingIconColors(LeadingIconContainer.Filled, c.accent, tileBorder, c.onAccent)
            else -> LeadingIconColors(LeadingIconContainer.Filled, c.primaryContainer, null, c.onPrimaryContainer)
        }
        LeadingIconTone.Danger -> {
            // Rows sit on cards or straight on the page: the error ink must read on both.
            val card = if (c.card.alpha < 1f) c.surface else c.card
            val worse = if (ColorContrast.ratio(c.error, card) < ColorContrast.ratio(c.error, c.background)) card else c.background
            val ink = ColorContrast.ensure(c.error, worse, 4.5f)
            when {
                plain -> LeadingIconColors(LeadingIconContainer.None, Color.Transparent, null, ink)
                outlined -> LeadingIconColors(LeadingIconContainer.Outlined, Color.Transparent, ContainerBorder(1.dp, ink), ink)
                filledControls -> LeadingIconColors(LeadingIconContainer.Filled, c.error, tileBorder, ColorContrast.ensure(c.onError, c.error, 4.5f))
                else -> {
                    val tile = c.material.errorContainer
                    LeadingIconColors(LeadingIconContainer.Filled, tile, null, ColorContrast.ensure(c.material.onErrorContainer, tile, 4.5f))
                }
            }
        }
    }
}

/**
 * Header above a group of rows. Styled per theme: Paper prints a newspaper section rule,
 * Terminal a "#" comment, Brutal a bold label with an accent bar, Neon a glowing caption.
 *
 * The title has priority over the optional [action]: it wraps (up to three lines) instead of being
 * cut. Next to a compact action (an icon button) it may take two lines; when it needs more, or the
 * action is wide (a text button at 200 % text), the action moves below the title, at the end.
 */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val traits = tokens.traits
    val locale = LocalConfiguration.current.locales[0]
    val label = when {
        traits.bracketedLabels -> "# $text"
        traits.uppercaseLabels -> text.uppercase(locale)
        else -> text
    }
    val color = when {
        traits.textGlow && !traits.bracketedLabels -> c.accent
        traits.bracketedLabels -> c.onSurfaceVariant
        c.isDynamic || tokens.border.width == 0.dp -> c.primary
        else -> c.onSurfaceVariant
    }
    val masthead = traits.headerDecor == HeaderDecor.Masthead
    val rule = traits.headerDecor == HeaderDecor.Rule
    val mastheadRules: Modifier = if (masthead) {
        Modifier.drawBehind {
            val ink = c.onBackground
            drawRect(ink, size = Size(size.width, 2.dp.toPx()))
            drawRect(ink, topLeft = Offset(0f, 4.dp.toPx()), size = Size(size.width, 0.75.dp.toPx()))
        }
    } else {
        Modifier
    }
    // Brutal / Retro LCD: a short bar under the title (drawn in the room the layout keeps below it).
    val ruleBar: Modifier = if (rule) {
        val bar = c.accent.takeIf { tokens.border.outlineFilledControls } ?: c.outline
        Modifier.drawBehind {
            drawRect(bar, topLeft = Offset(0f, size.height + (SectionRuleSpace - 4.dp).toPx()), size = Size(28.dp.toPx(), 4.dp.toPx()))
        }
    } else {
        Modifier
    }
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = tokens.spacing.lg, end = tokens.spacing.sm, top = tokens.spacing.lg, bottom = tokens.spacing.xs)
            .then(mastheadRules)
            .padding(top = if (masthead) 10.dp else 0.dp, bottom = if (rule) 0.dp else 2.dp),
        content = {
            Text(
                text = label,
                style = tokens.typography.sectionLabel.forText(text).let {
                    if (traits.textGlow && !traits.bracketedLabels) it.copy(shadow = glowShadow(color, 14f)) else it
                },
                color = color,
                maxLines = SectionTitleMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = ruleBar,
            )
            if (action != null) Box { action() }
        },
    ) { measurables, constraints ->
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else measurables[0].maxIntrinsicWidth(Constraints.Infinity)
        val below = if (rule) SectionRuleSpace.roundToPx() else 0
        val title = measurables[0]
        val action = measurables.getOrNull(1)?.measure(Constraints(maxWidth = width))
        if (action == null) {
            val t = title.measure(Constraints(maxWidth = width))
            return@Layout layout(width, constraints.constrainHeight(t.height + below)) { t.placeRelative(0, 0) }
        }
        val gap = SectionActionGap.roundToPx()
        val room = width - action.width - gap
        val arrangement = if (room <= 0) {
            SectionHeaderLayout.ActionBelow
        } else {
            chooseSectionHeaderLayout(
                titleWidth = title.maxIntrinsicWidth(Constraints.Infinity),
                oneLineHeight = title.minIntrinsicHeight(Constraints.Infinity),
                heightBesideAction = title.minIntrinsicHeight(room),
                actionWidth = action.width,
                width = width,
                gap = gap,
            )
        }
        when (arrangement) {
            SectionHeaderLayout.ActionBeside -> {
                val t = title.measure(Constraints(maxWidth = room))
                val height = constraints.constrainHeight(maxOf(t.height + below, action.height))
                layout(width, height) {
                    t.placeRelative(0, (height - t.height - below) / 2)
                    action.placeRelative(width - action.width, (height - action.height) / 2)
                }
            }
            SectionHeaderLayout.ActionBelow -> {
                val t = title.measure(Constraints(maxWidth = width))
                val actionTop = t.height + below + SectionActionBelowGap.roundToPx()
                layout(width, constraints.constrainHeight(actionTop + action.height)) {
                    t.placeRelative(0, 0)
                    action.placeRelative(width - action.width, actionTop)
                }
            }
        }
    }
}

/** Where a [SectionHeader]'s action goes. */
internal enum class SectionHeaderLayout { ActionBeside, ActionBelow }

internal const val SectionTitleMaxLines = 3

private val SectionRuleSpace = 8.dp
private val SectionActionGap = 8.dp
private val SectionActionBelowGap = 4.dp

/**
 * Keeps the action beside the title when the title fits there on one line, or on two lines next
 * to a compact action (at most 40 % of the [width]); otherwise the action goes below. Sizes in
 * pixels; the heights are the title's at an unlimited width and at the width left by the action.
 */
internal fun chooseSectionHeaderLayout(
    titleWidth: Int,
    oneLineHeight: Int,
    heightBesideAction: Int,
    actionWidth: Int,
    width: Int,
    gap: Int,
): SectionHeaderLayout {
    val room = width - actionWidth - gap
    return when {
        room <= 0 -> SectionHeaderLayout.ActionBelow
        titleWidth <= room -> SectionHeaderLayout.ActionBeside
        actionWidth <= width * 0.4f && heightBesideAction <= oneLineHeight * 2.5f -> SectionHeaderLayout.ActionBeside
        else -> SectionHeaderLayout.ActionBelow
    }
}

/** A settings row with a switch; the whole row toggles (single TalkBack target). */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val haptics = rememberAppHaptics()
    ListRowLayout(
        modifier = modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = {
                haptics.toggle(it)
                onCheckedChange(it)
            },
        ),
        headline = title,
        supporting = summary,
        overline = null,
        leadingIcon = icon,
        leading = null,
        trailing = { AppSwitch(checked = checked, onCheckedChange = null, enabled = enabled) },
        enabled = enabled,
        supportingColor = AppTheme.colors.onSurfaceVariant,
    )
}

/**
 * A settings row showing its current [value] under the title in the accent colour (One UI style),
 * opening a picker on click.
 */
@Composable
fun SettingsValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    AppListItem(
        headline = title,
        supporting = value,
        supportingColor = readableAccent(),
        leadingIcon = icon,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
    )
}

/**
 * The primary colour adjusted (if needed) to stay readable as text on both cards and the page.
 */
@Composable
fun readableAccent(): Color {
    val c = AppTheme.colors
    val card = if (c.card.alpha < 1f) c.surface else c.card
    val worse = if (ColorContrast.ratio(c.primary, card) < ColorContrast.ratio(c.primary, c.background)) card else c.background
    return ColorContrast.ensure(c.primary, worse, 4.5f)
}

/** A settings row that navigates to another screen. */
@Composable
fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    trailingText: String? = null,
) {
    val tokens = AppTheme.tokens
    AppListItem(
        headline = title,
        supporting = summary,
        leadingIcon = icon,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (trailingText != null) {
                    Text(trailingText, style = tokens.typography.bodyMedium.forText(trailingText), color = tokens.colors.onSurfaceVariant, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                }
                if (tokens.traits.bracketedLabels) {
                    Text(">", style = tokens.typography.titleMedium, color = tokens.colors.onSurfaceVariant)
                } else {
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = tokens.colors.onSurfaceVariant)
                }
            }
        },
    )
}
