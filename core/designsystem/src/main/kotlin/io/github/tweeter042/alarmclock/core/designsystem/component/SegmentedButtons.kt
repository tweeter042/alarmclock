package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.NavIndicator
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import kotlin.math.ceil

/**
 * A single-choice segmented control ("12 h | 24 h", "Easy | Hard"). The selected segment slides
 * with the theme's motion.
 *
 * Segments share the width equally. When a label does not fit its segment on one line (200 %
 * text, Thai, long translations) the control adapts by itself, so callers need no fallback:
 * labels wrap onto two lines while every word still fits its segment, otherwise the options stack
 * vertically, one full-width row each. TalkBack reads a radio group in every layout.
 */
@Composable
fun AppSegmentedButtons(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icons: List<ImageVector?>? = null,
) {
    if (options.isEmpty()) return
    val tokens = AppTheme.tokens
    val traits = tokens.traits
    val locale = LocalConfiguration.current.locales[0]
    val labels = options.map { if (traits.uppercaseLabels) it.uppercase(locale) else it }
    val hasIcon = options.indices.map { icons?.getOrNull(it) != null }
    // Bold, as the selected segment is drawn, so selecting never changes the layout.
    val measureStyle = tokens.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val visuals = segmentVisuals()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val widthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else Constraints.Infinity
        val layout = remember(labels, hasIcon, measureStyle, widthPx, density) {
            measureSegments(measurer, density, labels, hasIcon, measureStyle, widthPx)
        }
        val state = SegmentsState(labels, options, selectedIndex.coerceIn(0, options.lastIndex), onSelect, enabled, icons)
        val segmentWidth = if (constraints.hasBoundedWidth) maxWidth / options.size else Dp.Unspecified
        when (layout) {
            SegmentedLayout.SingleLine -> HorizontalSegments(state, visuals, segmentWidth, wrap = false)
            SegmentedLayout.TwoLines -> HorizontalSegments(state, visuals.tall(), segmentWidth, wrap = true)
            SegmentedLayout.Stacked -> StackedSegments(state, visuals.stacked())
        }
    }
}

/** How [AppSegmentedButtons] lays its options out. */
internal enum class SegmentedLayout {
    /** Equal segments in one row, each label on one line (the regular look). */
    SingleLine,

    /** Equal segments in one row; labels wrap onto at most two lines between words. */
    TwoLines,

    /** One full-width row per option. */
    Stacked,
}

/** Horizontal room a label keeps from its segment's edges (and the selection's rounded ends). */
internal val SegmentLabelPadding: Dp = 12.dp

/** Icon (18 dp) plus the gap before the label. */
internal val SegmentIconWidth: Dp = 24.dp

/**
 * Picks the layout from measured label widths (pixels, icons included): the regular row when
 * every label fits its segment ([segmentRoom]) on one line; two-line labels when every word fits
 * and no label needs more than [maxLines] lines; otherwise stacked rows.
 */
internal fun chooseSegmentedLayout(
    singleLine: List<Float>,
    longestWord: List<Float>,
    wrappedLines: List<Int>,
    segmentRoom: Float,
    maxLines: Int = 2,
): SegmentedLayout = when {
    singleLine.all { it <= segmentRoom } -> SegmentedLayout.SingleLine
    longestWord.all { it <= segmentRoom } && wrappedLines.all { it <= maxLines } -> SegmentedLayout.TwoLines
    else -> SegmentedLayout.Stacked
}

private fun measureSegments(
    measurer: TextMeasurer,
    density: Density,
    labels: List<String>,
    hasIcon: List<Boolean>,
    style: TextStyle,
    widthPx: Int,
): SegmentedLayout {
    if (widthPx == Constraints.Infinity) return SegmentedLayout.SingleLine
    val padding = with(density) { SegmentLabelPadding.toPx() }
    val iconPx = with(density) { SegmentIconWidth.toPx() }
    val room = widthPx.toFloat() / labels.size - 2 * padding
    val single = ArrayList<Float>(labels.size)
    val words = ArrayList<Float>(labels.size)
    val lines = ArrayList<Int>(labels.size)
    labels.forEachIndexed { i, label ->
        val labelStyle = style.forText(label)
        val icon = if (hasIcon[i]) iconPx else 0f
        val line = measurer.measure(label, labelStyle, maxLines = 1, softWrap = false)
        single += line.size.width + icon
        words += ceil(line.multiParagraph.intrinsics.minIntrinsicWidth) + icon
        val textRoom = (room - icon).toInt().coerceAtLeast(1)
        lines += measurer.measure(label, labelStyle, constraints = Constraints(maxWidth = textRoom)).lineCount
    }
    return chooseSegmentedLayout(single, words, lines, room)
}

/** What the segments show and do. */
private class SegmentsState(
    val labels: List<String>,
    val options: List<String>,
    val index: Int,
    val onSelect: (Int) -> Unit,
    val enabled: Boolean,
    val icons: List<ImageVector?>?,
)

/** The theme's look for the control: container, selection indicator and separators. */
private data class SegmentVisuals(
    val containerShape: Shape,
    val containerFill: Brush?,
    val containerBorder: ContainerBorder?,
    val containerShadow: ShadowSpec,
    val indicatorShape: Shape,
    val indicatorColor: Color,
    val indicatorInset: Dp,
    /** Paper marks the selection with a bar under it instead of a fill. */
    val underline: Boolean,
    /** Brutal / Pixel / Neon rule lines between segments. */
    val separator: ContainerBorder?,
    /** The theme's button shape and plain outline, for a stacked underline control. */
    val buttonShape: Shape,
    val outline: ContainerBorder,
) {
    /**
     * For segments taller than one line: fully rounded (pill) ends would bulge into the labels,
     * so they become the corners of a one-line control.
     */
    fun tall(): SegmentVisuals = copy(
        containerShape = containerShape.pillAsCorners(OneLineHeight / 2),
        indicatorShape = indicatorShape.pillAsCorners(OneLineHeight / 2 - indicatorInset),
    )

    /**
     * For stacked rows. An underline (Paper) would read as a rule between the rows and leave the
     * control without an edge, so stacked rows get the outline and a filled selection instead.
     */
    fun stacked(): SegmentVisuals = if (!underline) {
        tall()
    } else {
        copy(underline = false, containerBorder = outline, indicatorShape = buttonShape, indicatorInset = 4.dp).tall()
    }
}

private val OneLineHeight: Dp = 48.dp

private fun Shape.pillAsCorners(radius: Dp): Shape = if (this == CircleShape) RoundedCornerShape(radius) else this

@Composable
private fun segmentVisuals(): SegmentVisuals {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val traits = tokens.traits
    val outlinedControls = tokens.border.outlineFilledControls
    val underline = traits.navIndicator == NavIndicator.Underline
    return SegmentVisuals(
        containerShape = tokens.shapes.button,
        containerFill = when {
            outlinedControls -> SolidColor(c.surface)
            traits.cardFill == CardFill.Frosted -> SolidColor(c.card)
            else -> null
        },
        containerBorder = when {
            outlinedControls -> filledControlBorder()
            traits.bracketedLabels -> ContainerBorder(1.dp, c.outline, dashed = true)
            underline -> null
            traits.cardFill == CardFill.Frosted -> ContainerBorder(1.dp, c.cardBorder)
            else -> ContainerBorder(1.dp, c.outline)
        },
        containerShadow = if (outlinedControls) tokens.smallShadow else ShadowSpec.None,
        indicatorShape = if (outlinedControls || traits.bracketedLabels) RectangleShape else tokens.shapes.button,
        indicatorColor = if (traits.outlinedPrimary) c.primary.copy(alpha = 0.18f) else c.primary,
        indicatorInset = if (outlinedControls || underline || traits.bracketedLabels) 0.dp else 4.dp,
        underline = underline,
        separator = if (outlinedControls) ContainerBorder(tokens.border.width, tokens.border.color) else null,
        buttonShape = tokens.shapes.button,
        outline = ContainerBorder(1.dp, c.outline),
    )
}

/**
 * Segments side by side, each [segmentWidth] wide, with the sliding selection (one or two lines;
 * all segments as tall as the tallest label). Without a width limit ([segmentWidth] unspecified,
 * e.g. in a horizontally scrolling row) the segments are as wide as the widest label and the
 * selection is drawn in place.
 */
@Composable
private fun HorizontalSegments(state: SegmentsState, v: SegmentVisuals, segmentWidth: Dp, wrap: Boolean) {
    val tokens = AppTheme.tokens
    val sliding = segmentWidth != Dp.Unspecified
    Box(
        Modifier
            .then(if (sliding) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max))
            .height(IntrinsicSize.Min)
            .themedContainer(v.containerShape, v.containerFill, v.containerBorder, v.containerShadow)
            .selectableGroup(),
    ) {
        if (sliding) {
            val indicatorX by animateDpAsState(segmentWidth * state.index, tokens.motion.spec(), label = "segment")
            Box(
                Modifier
                    .offset { IntOffset(indicatorX.roundToPx(), 0) }
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .padding(v.indicatorInset)
                    .indicator(v, selected = true),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            state.options.indices.forEach { i ->
                Segment(
                    state = state,
                    i = i,
                    v = v,
                    wrap = wrap,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(if (i > 0 && v.separator != null) Modifier.separator(v.separator, vertical = true) else Modifier),
                    selection = if (sliding) null else { { Modifier.padding(v.indicatorInset).indicator(v, selected = i == state.index) } },
                )
            }
        }
    }
}

/** One full-width row per option; the selection fades between rows. */
@Composable
private fun StackedSegments(state: SegmentsState, v: SegmentVisuals) {
    val motion = AppTheme.motion
    Column(
        Modifier
            .fillMaxWidth()
            .themedContainer(v.containerShape, v.containerFill, v.containerBorder, v.containerShadow)
            .selectableGroup(),
    ) {
        state.options.indices.forEach { i ->
            val selected = i == state.index
            val fill by animateColorAsState(
                if (selected) v.indicatorColor else v.indicatorColor.copy(alpha = 0f),
                motion.fade(),
                label = "segmentFill",
            )
            Segment(
                state = state,
                i = i,
                v = v,
                wrap = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (i > 0 && v.separator != null) Modifier.separator(v.separator, vertical = false) else Modifier),
                selection = {
                    Modifier
                        .padding(v.indicatorInset)
                        .indicator(v, selected = selected, fill = fill)
                },
            )
        }
    }
}

/**
 * One option: clickable as a radio button over its whole area, with the label (and icon)
 * centred. [selection] draws the stacked layout's per-row selection inside the row.
 */
@Composable
private fun Segment(
    state: SegmentsState,
    i: Int,
    v: SegmentVisuals,
    wrap: Boolean,
    modifier: Modifier,
    selection: (@Composable () -> Modifier)? = null,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val traits = tokens.traits
    val haptics = rememberAppHaptics()
    val selected = i == state.index
    val content = when {
        !state.enabled -> c.disabledContent
        selected && v.underline -> c.primary
        selected && traits.outlinedPrimary -> c.primary
        selected -> c.onPrimary
        else -> c.onSurface
    }
    val option = state.options[i]
    Box(
        modifier
            .heightIn(min = OneLineHeight)
            .selectable(
                selected = selected,
                enabled = state.enabled,
                role = Role.RadioButton,
                onClick = {
                    if (!selected) {
                        haptics.tick()
                        state.onSelect(i)
                    }
                },
            )
            .then(selection?.invoke() ?: Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = SegmentLabelPadding, vertical = if (wrap) 8.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.icons?.getOrNull(i)?.let {
                Icon(it, null, tint = content, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(SegmentIconWidth - 18.dp))
            }
            Text(
                text = state.labels[i],
                style = tokens.typography.labelLarge.forText(option).copy(
                    fontWeight = if (selected) FontWeight.Bold else tokens.typography.labelLarge.fontWeight,
                ),
                color = content,
                maxLines = if (wrap) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * The selection mark in [fill] (the theme's indicator colour unless animating): a filled shape,
 * or Paper's bar under the label. Nothing when not [selected] (unless [fill] is fading out).
 */
private fun Modifier.indicator(v: SegmentVisuals, selected: Boolean, fill: Color = if (selected) v.indicatorColor else Color.Transparent): Modifier =
    if (fill.alpha <= 0f) {
        this
    } else if (v.underline) {
        drawBehind {
            val h = 3.dp.toPx()
            drawRect(fill, topLeft = Offset(0f, size.height - h), size = Size(size.width, h))
        }
    } else {
        themedContainer(v.indicatorShape, SolidColor(fill), null, ShadowSpec.None)
    }

/** A rule between two segments: left edge in a row, top edge in a stack. */
private fun Modifier.separator(line: ContainerBorder, vertical: Boolean): Modifier = drawBehind {
    val w = line.width.toPx()
    if (vertical) {
        drawRect(line.color, size = Size(w, size.height))
    } else {
        drawRect(line.color, size = Size(size.width, w))
    }
}
