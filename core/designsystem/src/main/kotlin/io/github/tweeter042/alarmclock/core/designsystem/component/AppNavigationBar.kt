package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.NavIndicator
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId

/**
 * Bottom navigation bar. Put [AppNavigationItem]s inside. Handles the navigation-bar inset.
 *
 * Labels are always shown whole and apart from their neighbours, as in One UI's own apps. At
 * 100 % text each label has one line and shrinks a little when it is too long for its tab. With
 * larger text a label grows only up to [NavLabelMaxScale] (130 %) of its size while icons and the
 * rest of the app keep scaling, and every tab makes room for two tightly spaced lines: labels wrap
 * between words (Thai between its words too) and shrink only if a single word is too wide. The
 * bar grows to fit, so the icons stay in line and every tab remains a large touch target.
 */
@Composable
fun AppNavigationBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val density = LocalDensity.current
    val labels = remember(tokens.typography.labelMedium, density) { navLabelLayout(tokens.typography.labelMedium, density) }
    val labelArea = rememberNavLabelAreaHeight(labels, tokens.typography.labelMedium)
    val barHeight = if (labels.lines == 1) {
        NavBarHeight
    } else {
        val dot = if (tokens.traits.navIndicator == NavIndicator.Dot) NavDotSpace else 0.dp
        maxOf(NavBarHeight, NavIconBoxHeight + NavIconLabelGap + labelArea + dot + NavBarVerticalPadding * 2)
    }
    val fill = when {
        tokens.traits.cardFill == CardFill.Frosted -> c.surface.copy(alpha = 0.86f)
        tokens.traits.cardFill == CardFill.Outline -> Color.Black
        c.isDynamic || tokens.themeId == ThemeId.MATERIAL_YOU -> c.material.surfaceContainer
        tokens.border.outlineFilledControls -> c.surface
        else -> c.background
    }
    Box(
        modifier
            .fillMaxWidth()
            .background(fill)
            .barEdge(tokens, top = true)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(barHeight)
                .padding(horizontal = 8.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * One destination of [AppNavigationBar]. The [label] is always shown whole (see the bar for how
 * it fits large text), and TalkBack reads it in full.
 */
@Composable
fun RowScope.AppNavigationItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    selectedIcon: ImageVector? = null,
    badgeCount: Int? = null,
    enabled: Boolean = true,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val traits = tokens.traits
    val haptics = rememberAppHaptics()
    val interaction = remember { MutableInteractionSource() }
    val shown by animateFloatAsState(if (selected) 1f else 0f, tokens.motion.spec(), label = "navIndicator")
    val text = label.let { if (traits.uppercaseLabels) it.uppercase(currentLocale) else it }
    val labelStyle = tokens.typography.labelMedium
    val density = LocalDensity.current
    val labels = remember(labelStyle, density) { navLabelLayout(labelStyle, density) }
    val labelAreaHeight = rememberNavLabelAreaHeight(labels, labelStyle)
    val fit = remember(labels) { NavLabelFit(min = labels.min, max = labels.max) }

    val iconTint by animateColorAsState(
        when {
            !enabled -> c.disabledContent
            !selected -> c.onSurfaceVariant
            traits.navIndicator == NavIndicator.Pill -> c.onPrimaryContainer
            traits.navIndicator == NavIndicator.Block -> if (tokens.themeId == ThemeId.FLIP_CLOCK) c.flipDigit else c.onPrimary
            else -> c.primary
        },
        tokens.motion.fade(),
        label = "navTint",
    )
    val labelColor = when {
        !enabled -> c.disabledContent
        selected && (traits.navIndicator == NavIndicator.GlowLine || traits.navIndicator == NavIndicator.Dot || traits.navIndicator == NavIndicator.Underline) -> c.primary
        selected -> c.onSurface
        else -> c.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.Tab,
                interactionSource = interaction,
                indication = ripple(bounded = false, radius = 36.dp),
                onClick = {
                    if (!selected) haptics.tick()
                    onClick()
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // A fixed box: a badge that grows with large text overflows it instead of pushing this tab's
        // icon and label out of line with the others.
        Box(Modifier.size(width = NavIconBoxWidth, height = NavIconBoxHeight), contentAlignment = Alignment.Center) {
            val indicator: Modifier = when (traits.navIndicator) {
                NavIndicator.Pill -> Modifier
                    .graphicsLayer { alpha = shown; scaleX = 0.6f + 0.4f * shown }
                    .themedContainer(CircleShape, SolidColor(c.primaryContainer), null, ShadowSpec.None)
                NavIndicator.Block -> Modifier
                    .graphicsLayer { alpha = shown }
                    .themedContainer(
                        tokens.shapes.indicator,
                        SolidColor(if (tokens.themeId == ThemeId.FLIP_CLOCK) c.flipCard else c.primary),
                        filledControlBorder(),
                        ShadowSpec.None,
                    )
                NavIndicator.Bracket -> Modifier
                    .graphicsLayer { alpha = shown }
                    .background(c.primary.copy(alpha = 0.16f))
                else -> Modifier
            }
            Box(Modifier.size(width = NavIconBoxWidth, height = NavIconBoxHeight).then(indicator))
            if (traits.navIndicator == NavIndicator.GlowLine && selected) {
                Box(
                    Modifier
                        .offset(y = (-22).dp)
                        .size(width = 28.dp, height = 3.dp)
                        .themedContainer(CircleShape, SolidColor(c.primary), null, ShadowSpec.Glow(8.dp, c.glow.copy(alpha = 0.8f))),
                )
            }
            Icon(
                imageVector = if (selected && selectedIcon != null) selectedIcon else icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp),
            )
            if (badgeCount != null) {
                AppBadge(
                    count = badgeCount,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-8).dp, y = (-2).dp)
                        .wrapContentSize(Alignment.TopEnd, unbounded = true),
                )
            }
        }
        Spacer(Modifier.height(NavIconLabelGap))
        // With large text every tab keeps room for two lines (and the dot), so the icons stay in line;
        // the label and its underline or dot sit at the top of that room.
        val labelArea = if (labels.lines > 1) {
            Modifier.height(labelAreaHeight + if (traits.navIndicator == NavIndicator.Dot) NavDotSpace else 0.dp)
        } else {
            Modifier
        }
        val shownText = if (traits.navIndicator == NavIndicator.Bracket && selected) "[$text]" else text
        val textStyle = labelStyle.forText(text).copy(
            fontWeight = if (selected) FontWeight.Bold else labelStyle.fontWeight,
            fontSize = labels.max,
            lineHeight = labels.lineHeight,
            // Two lines of even length ("นาฬิกา / จับเวลา" rather than "นาฬิกาจับ / เวลา").
            lineBreak = if (labels.lines > 1) LineBreak.Heading else labelStyle.lineBreak,
        )
        // A label that shrinks to fit stays centred on a line of full-size height, in line with the
        // others.
        val measurer = rememberTextMeasurer()
        val fullLineHeight = remember(shownText, textStyle, measurer, density) {
            with(density) { measurer.measure(shownText, textStyle, maxLines = 1, softWrap = false).size.height.toDp() }
        }
        Column(labelArea.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().heightIn(min = fullLineHeight), contentAlignment = Alignment.Center) {
                Text(
                    text = shownText,
                    style = textStyle,
                    color = labelColor,
                    maxLines = labels.lines,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    autoSize = fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (selected && traits.navIndicator == NavIndicator.Underline) {
                                Modifier.drawBehind {
                                    val h = 2.dp.toPx()
                                    val w = size.width * 0.4f
                                    drawRect(c.primary, topLeft = Offset((size.width - w) / 2, size.height + 1.dp.toPx()), size = Size(w, h))
                                }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = NavLabelSidePadding),
                )
            }
            if (traits.navIndicator == NavIndicator.Dot) {
                Spacer(Modifier.height(NavDotSpace - NavDotSize))
                Box(Modifier.size(NavDotSize).graphicsLayer { alpha = shown }.background(c.primary, CircleShape))
            }
        }
    }
}

private val NavBarHeight = 76.dp
private val NavIconBoxWidth = 60.dp
private val NavIconBoxHeight = 32.dp
private val NavIconLabelGap = 4.dp
private val NavDotSize = 4.dp

/** The Dot indicator (AMOLED) under the label, with its gap. */
private val NavDotSpace = 7.dp

/** Room above and below the tabs when two-line labels make the bar taller than [NavBarHeight]. */
private val NavBarVerticalPadding = 6.dp

/** Extra height of a two-line label area: Thai vowels and tone marks reach past the line box. */
private val NavLabelMarkRoom = 3.dp

/**
 * A navigation label grows with the text size up to this factor of its 100 % size and no further,
 * so five labels fit side by side on a phone at 200 % text. Icons and the rest of the app keep
 * scaling.
 */
internal const val NavLabelMaxScale = 1.3f

/**
 * The smallest a label shrinks to (relative to its 100 % size) when it is too long for its tab,
 * e.g. Paper's widely tracked "WORLD CLOCK" on a 384 dp wide phone at 100 % text.
 */
internal const val NavLabelMinScale = 0.5f

/**
 * Line height of two-line labels, relative to their font size: tight, yet room for Thai marks.
 * Tall fonts still lay out more (see [rememberNavLabelAreaHeight]).
 */
internal const val NavLabelTwoLineHeight = 1.3f

/** Room a label keeps on each side inside its tab, so neighbouring labels never run together. */
internal val NavLabelSidePadding = 3.dp

/** How navigation labels are set at the current text size (see [navLabelLayout]). */
internal class NavLabelLayout(
    /** The largest font size; labels shrink from it only when they do not fit. */
    val max: TextUnit,
    /** The smallest font size. */
    val min: TextUnit,
    val lineHeight: TextUnit,
    /** Lines every label may use and every tab keeps room for: 1 at 100 % text, else 2. */
    val lines: Int,
) {
    /**
     * Height of [lines] label lines of [lineHeight], with room for Thai marks above the first and
     * below the last: the least a tab keeps ([rememberNavLabelAreaHeight] measures the real lines).
     */
    fun areaHeight(density: Density): Dp = with(density) { (lineHeight.toPx() * lines).toDp() } + NavLabelMarkRoom
}

/** A label line in both the theme's Latin and its Thai font, with marks stacked over a consonant. */
private const val NavLabelSampleLine = "Ag กิ่"

/**
 * Height every tab keeps for its label with large text: [NavLabelLayout.lines] lines at the
 * largest size, measured in the theme's label font, plus [NavLabelMarkRoom]; never less than
 * [NavLabelLayout.areaHeight]. The first line keeps its fonts' whole ascent and the last their
 * whole descent, so in tall fonts two lines take more than [NavLabelTwoLineHeight] × the size each
 * (Minimal's IBM Plex Sans Thai is 1.65 × its size from ascent to descent; Paper, Neon, Terminal's
 * Thai and others are tall too). Were the room only the nominal one, the second line would not fit
 * and [NavLabelFit] would shrink a label whose every word fits its tab. At 100 % text labels have
 * one line and no fixed area.
 */
@Composable
internal fun rememberNavLabelAreaHeight(labels: NavLabelLayout, labelStyle: TextStyle): Dp {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    return remember(labels, labelStyle, measurer, density) {
        val least = labels.areaHeight(density)
        if (labels.lines == 1) return@remember least
        val sample = List(labels.lines) { NavLabelSampleLine }.joinToString("\n")
        // Selected labels are bold, and a weight can come from a font file with metrics of its own.
        val tallest = listOf(labelStyle.fontWeight, FontWeight.Bold).maxOf { weight ->
            val style = labelStyle.copy(
                fontSize = labels.max,
                lineHeight = labels.lineHeight,
                fontWeight = weight,
                letterSpacing = TextUnit.Unspecified,
            )
            measurer.measure(sample, style).size.height
        }
        maxOf(with(density) { tallest.toDp() } + NavLabelMarkRoom, least)
    }
}

/**
 * Navigation labels in [style] at [density]'s text size. Up to 100 % text: the style's own size
 * and line height on one line. Larger text: the size grows up to [NavLabelMaxScale] × the 100 %
 * size and stops there, on two lines of [NavLabelTwoLineHeight]. Either way a label may shrink to
 * [NavLabelMinScale] × its 100 % size. Sizes are worked out in pixels and converted to sp once, so
 * the platform's non-linear font scaling cannot distort them.
 */
internal fun navLabelLayout(style: TextStyle, density: Density): NavLabelLayout = with(density) {
    // The label's size at 100 % text, in pixels: sp equal dp there.
    val nominalPx = style.fontSize.value * this.density
    val currentPx = style.fontSize.toPx()
    val sizePx = minOf(currentPx, nominalPx * NavLabelMaxScale)
    val minPx = minOf(nominalPx * NavLabelMinScale, sizePx)
    if (currentPx <= nominalPx * 1.01f) {
        NavLabelLayout(max = style.fontSize, min = minPx.toSp(), lineHeight = style.lineHeight, lines = 1)
    } else {
        NavLabelLayout(max = sizePx.toSp(), min = minPx.toSp(), lineHeight = (sizePx * NavLabelTwoLineHeight).toSp(), lines = 2)
    }
}

/**
 * Picks a navigation label's font size: [max] when the label fits its tab, else the largest size
 * down to [min] at which it fits without an ellipsis, a lost line or a word broken across lines
 * (a word wider than the tab would otherwise be split).
 */
internal class NavLabelFit(private val min: TextUnit, private val max: TextUnit) : TextAutoSize {

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        if (fits(constraints, text, max)) return max
        var fitting = min.toPx()
        var tooLarge = max.toPx()
        while (tooLarge - fitting > 0.25f) {
            val middle = (fitting + tooLarge) / 2f
            if (fits(constraints, text, middle.toSp())) fitting = middle else tooLarge = middle
        }
        return fitting.toSp()
    }

    private fun TextAutoSizeLayoutScope.fits(constraints: Constraints, text: AnnotatedString, fontSize: TextUnit): Boolean {
        val layout = performLayout(constraints, text, fontSize)
        // The widest word must fit the line, or the line breaker would split it.
        return !layout.hasVisualOverflow &&
            (0 until layout.lineCount).none { layout.isLineEllipsized(it) } &&
            (!constraints.hasBoundedWidth || layout.multiParagraph.intrinsics.minIntrinsicWidth <= constraints.maxWidth)
    }

    override fun equals(other: Any?): Boolean = other is NavLabelFit && other.min == min && other.max == max

    override fun hashCode(): Int = 31 * min.hashCode() + max.hashCode()
}
