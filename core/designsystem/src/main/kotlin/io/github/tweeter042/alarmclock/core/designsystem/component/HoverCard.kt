package io.github.tweeter042.alarmclock.core.designsystem.component

import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.tweeter042.alarmclock.core.designsystem.R
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.CardFill
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.format.LocalizedFormat
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/** Timing and sizes of [HoverCardBox] and [AppHoverCard]. */
object HoverCardDefaults {
    /** How long an S Pen or mouse rests over the anchor before its card shows. */
    const val DelayMillis: Long = 350L

    /** Space between the anchor and the card. */
    val Gap: Dp = 8.dp

    /** Smallest distance between the card and the edges of the screen, inside the system bars. */
    val ScreenMargin: Dp = 8.dp

    /** The card's width: never skinny, and lines stay readable on a 6.8" phone and in DeX. */
    val MinWidth: Dp = 220.dp
    val MaxWidth: Dp = 360.dp

    /** Below this much room above and below the anchor the card does not show at all. */
    val MinHeight: Dp = 64.dp
}

// --- Hover rules (pure) ---------------------------------------------------------------------

/** What one pointer event does to a hover card. */
internal enum class HoverReaction {
    /** A hovering S Pen or mouse: start the delay (unless it runs or the card shows already). */
    Arm,

    /** Leave, touch, press, scroll or a finger: the card goes at once. */
    Hide,

    /** Nothing changes (e.g. a mouse button released while the pointer stays). */
    Ignore,
}

/** How pointer events show and hide a hover card. Pure and unit tested. */
internal object HoverCardRules {
    /**
     * Pointers that can hover without touching the screen: the S Pen or any other stylus (also
     * an eraser end) and mice / touchpads (Samsung DeX). Compose gets S Pen hover as ordinary
     * hover events (ACTION_HOVER_ENTER / MOVE / EXIT with TOOL_TYPE_STYLUS), so stylus and mouse
     * share one code path. A finger never hovers, so TalkBack's touch exploration (finger hover
     * events) cannot open a card either.
     */
    fun canHover(type: PointerType): Boolean =
        type == PointerType.Stylus || type == PointerType.Eraser || type == PointerType.Mouse

    /** [pressed]: any pointer of the event is down (a touch, a stylus tip, a mouse button). */
    fun reaction(eventType: PointerEventType, pointerType: PointerType?, pressed: Boolean): HoverReaction = when {
        eventType == PointerEventType.Exit -> HoverReaction.Hide
        eventType == PointerEventType.Press || pressed -> HoverReaction.Hide
        eventType == PointerEventType.Scroll -> HoverReaction.Hide
        pointerType == null -> HoverReaction.Ignore
        !canHover(pointerType) -> HoverReaction.Hide
        eventType == PointerEventType.Enter || eventType == PointerEventType.Move -> HoverReaction.Arm
        else -> HoverReaction.Ignore
    }
}

// --- Placement (pure) -------------------------------------------------------------------------

/** The area a card may cover, in window pixels: the window inside its system bars and a margin. */
@Immutable
internal data class HoverCardLimits(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val isEmpty: Boolean get() = right <= left || bottom <= top
}

/** Transparent room around the card inside its popup, in pixels, for the theme's shadow or glow. */
@Immutable
internal data class HoverCardInset(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)

/** Where a hover card goes next to its anchor. Pure and unit tested. */
internal object HoverCardPlacement {
    fun spaceAbove(anchor: IntRect, limits: HoverCardLimits, gap: Int): Int = (anchor.top - gap - limits.top).coerceAtLeast(0)

    fun spaceBelow(anchor: IntRect, limits: HoverCardLimits, gap: Int): Int = (limits.bottom - anchor.bottom - gap).coerceAtLeast(0)

    /** The tallest card that fits beside [anchor] without covering it: the larger of the two sides. */
    fun maxCardHeight(anchor: IntRect, limits: HoverCardLimits, gap: Int): Int =
        max(spaceAbove(anchor, limits, gap), spaceBelow(anchor, limits, gap))

    /**
     * Top-left corner of the popup that holds a card of [cardSize] inside [inset]. The card goes
     * above [anchor] when it fits there (the hand holding the S Pen hides what is below the tip),
     * otherwise below it, `gap` away from the anchor in both cases; given at most
     * [maxCardHeight], it fits on one side. It starts at the anchor's start edge and is pushed
     * inside [limits] sideways.
     */
    fun position(
        anchor: IntRect,
        cardSize: IntSize,
        limits: HoverCardLimits,
        gap: Int,
        inset: HoverCardInset = HoverCardInset(),
        rtl: Boolean = false,
    ): IntOffset {
        val preferredX = if (rtl) anchor.right - cardSize.width else anchor.left
        val x = preferredX.coerceIn(limits.left, max(limits.left, limits.right - cardSize.width))
        val above = spaceAbove(anchor, limits, gap)
        val below = spaceBelow(anchor, limits, gap)
        val y = when {
            cardSize.height <= above -> anchor.top - gap - cardSize.height
            cardSize.height <= below -> anchor.bottom + gap
            // Taller than both sides (only without the height limit): stay on screen.
            above > below -> limits.top
            else -> max(limits.top, min(anchor.bottom + gap, limits.bottom - cardSize.height))
        }
        return IntOffset(x - inset.left, y - inset.top)
    }
}

/** Places the popup of a hover card with [HoverCardPlacement]. */
internal class HoverCardPositionProvider(
    private val limits: HoverCardLimits,
    private val gap: Int,
    private val inset: HoverCardInset,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val card = IntSize(
            (popupContentSize.width - inset.left - inset.right).coerceAtLeast(0),
            (popupContentSize.height - inset.top - inset.bottom).coerceAtLeast(0),
        )
        val area = if (limits.isEmpty) HoverCardLimits(0, 0, windowSize.width, windowSize.height) else limits
        return HoverCardPlacement.position(anchorBounds, card, area, gap, inset, layoutDirection == LayoutDirection.Rtl)
    }
}

/** How far a theme's elevation reaches outside its container, per physical side. */
@Immutable
internal data class ShadowExtent(val left: Dp = 0.dp, val top: Dp = 0.dp, val right: Dp = 0.dp, val bottom: Dp = 0.dp) {
    fun toInset(density: Density): HoverCardInset = with(density) {
        HoverCardInset(left.roundToPx(), top.roundToPx(), right.roundToPx(), bottom.roundToPx())
    }
}

/** The room [this] shadow needs around a container (a hard shadow only towards its offset). */
internal fun ShadowSpec.extent(): ShadowExtent = when (this) {
    ShadowSpec.None -> ShadowExtent()
    is ShadowSpec.Soft -> ShadowExtent(radius, (radius - offsetY).coerceAtLeast(0.dp), radius, radius + offsetY)
    is ShadowSpec.HardOffset -> ShadowExtent(
        left = (-x).coerceAtLeast(0.dp),
        top = (-y).coerceAtLeast(0.dp),
        right = x.coerceAtLeast(0.dp),
        bottom = y.coerceAtLeast(0.dp),
    )
    is ShadowSpec.Glow -> ShadowExtent(radius, radius, radius, radius)
}

// --- State ------------------------------------------------------------------------------------

/** Whether a [HoverCardBox] shows its card, and where its anchor is. */
@Stable
internal class HoverCardState {
    /**
     * The anchor's bounds (window pixels) while the card shows, else null. The only snapshot
     * state: a list scrolling under hidden cards writes nothing that recomposes.
     */
    var shownAt: IntRect? by mutableStateOf(null)
        private set

    val isVisible: Boolean get() = shownAt != null

    /** The anchor's latest bounds in window pixels; null before its first layout. */
    var anchor: IntRect? = null
        private set

    private var pending: Job? = null

    /** A hovering pointer: shows the card after [delayMillis], unless it shows already or is about to. */
    fun arm(scope: CoroutineScope, delayMillis: Long) {
        if (isVisible || pending?.isActive == true) return
        pending = scope.launch {
            delay(delayMillis)
            shownAt = anchor
        }
    }

    /** Hides the card at once and forgets a pending show. */
    fun hide() {
        pending?.cancel()
        pending = null
        if (shownAt != null) shownAt = null
    }

    /**
     * The anchor was laid out at [bounds]. When it moved (a scroll, the row sliding away or
     * leaving the screen) the card goes; a new size alone (e.g. a countdown text) only updates it.
     */
    fun onAnchorPlaced(bounds: IntRect) {
        val previous = anchor
        if (previous == bounds) return
        anchor = bounds
        if (previous != null && previous.topLeft != bounds.topLeft) {
            hide()
        } else if (shownAt != null) {
            shownAt = bounds
        }
    }
}

/** Counts the presses on one screen ([AppScaffold]), so that any touch hides every hover card on it. */
@Stable
internal class HoverCardHost {
    var presses: Int by mutableIntStateOf(0)
        private set

    fun onPress() {
        presses++
    }
}

internal val LocalHoverCardHost = staticCompositionLocalOf<HoverCardHost?> { null }

/** Tells [host] about every press inside this element (seen first, never consumed). */
internal fun Modifier.reportPresses(host: HoverCardHost): Modifier = pointerInput(host) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Press) host.onPress()
        }
    }
}

/** Shows and hides [state]'s card from the pointer events over this element; consumes nothing. */
private fun Modifier.hoverCardTrigger(state: HoverCardState, delayMillis: Long): Modifier = pointerInput(state, delayMillis) {
    coroutineScope {
        val timers = this
        awaitPointerEventScope {
            while (true) {
                // The initial pass sees every event before the content (switches, buttons, the
                // card's own click) handles it; nothing is consumed, so those work as before.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val reaction = HoverCardRules.reaction(
                    eventType = event.type,
                    pointerType = event.changes.firstOrNull()?.type,
                    pressed = event.changes.any { it.pressed },
                )
                when (reaction) {
                    HoverReaction.Arm -> state.arm(timers, delayMillis)
                    HoverReaction.Hide -> state.hide()
                    HoverReaction.Ignore -> Unit
                }
            }
        }
    }
}

// --- Composables --------------------------------------------------------------------------------

/**
 * [content] with a floating card for pointer users. When an S Pen (Compose receives S Pen hover
 * as ordinary hover events; no Samsung SDK) or a mouse (Samsung DeX) rests over [content] for
 * [delayMillis], [card] floats next to it: above when it fits, otherwise below, fully on screen
 * and never covering [content]. Moving off [content], a touch anywhere on the screen, a scroll,
 * [content] moving or leaving the screen, or the app going to the background hides it at once.
 *
 * The card never takes a touch (its window is not touchable) and [content] keeps its clicks,
 * long presses, swipes and toggles: the pointer events are only watched, never consumed.
 * The card is an extra for pointer users, so [content] must give TalkBack the essentials itself.
 *
 * @param card usually an [AppHoverCard]; null (like [enabled] = false) turns the card off.
 */
@Composable
fun HoverCardBox(
    card: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    delayMillis: Long = HoverCardDefaults.DelayMillis,
    content: @Composable () -> Unit,
) {
    val active = enabled && card != null
    val state = remember { HoverCardState() }
    LaunchedEffect(active) { if (!active) state.hide() }
    // Leaving the app (home key, another app on top) while the pen hovers: no card on return.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.hide() }
    val host = LocalHoverCardHost.current
    if (host != null) {
        LaunchedEffect(host, state) {
            snapshotFlow { host.presses }.drop(1).collect { state.hide() }
        }
    }
    Box(
        modifier
            .onGloballyPositioned { state.onAnchorPlaced(IntRect(it.positionInWindow().round(), it.size)) }
            .then(if (active) Modifier.hoverCardTrigger(state, delayMillis) else Modifier),
    ) {
        content()
        val shownAt = state.shownAt
        if (card != null && active && shownAt != null) HoverCardPopup(shownAt, card)
    }
}

/** The card's window: never focused, never touched, placed exactly where [HoverCardPlacement] says. */
private val HoverCardPopupProperties = PopupProperties(
    flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    inheritSecurePolicy = true,
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
    excludeFromSystemGesture = false,
    usePlatformDefaultWidth = false,
)

@Composable
private fun HoverCardPopup(anchor: IntRect, card: @Composable () -> Unit) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val safe = WindowInsets.safeDrawing
    val margin = with(density) { HoverCardDefaults.ScreenMargin.roundToPx() }
    val gap = with(density) { HoverCardDefaults.Gap.roundToPx() }
    val limits = HoverCardLimits(
        left = safe.getLeft(density, direction) + margin,
        top = safe.getTop(density) + margin,
        right = window.width - safe.getRight(density, direction) - margin,
        bottom = window.height - safe.getBottom(density) - margin,
    )
    val maxHeight = HoverCardPlacement.maxCardHeight(anchor, limits, gap)
    if (limits.isEmpty || maxHeight < with(density) { HoverCardDefaults.MinHeight.roundToPx() }) return
    val maxWidth = min(limits.width, with(density) { HoverCardDefaults.MaxWidth.roundToPx() })
    val extent = AppTheme.shadow.extent()
    val inset = extent.toInset(density)
    val provider = remember(limits, gap, inset) { HoverCardPositionProvider(limits, gap, inset) }
    Popup(popupPositionProvider = provider, properties = HoverCardPopupProperties) {
        Box(Modifier.absolutePadding(extent.left, extent.top, extent.right, extent.bottom)) {
            Box(with(density) { Modifier.sizeIn(maxWidth = maxWidth.toDp(), maxHeight = maxHeight.toDp()) }) { card() }
        }
    }
}

/** One line of an [AppHoverCard]: an optional icon and a text; [emphasized] lines use the theme's accent. */
@Immutable
data class HoverCardLine(val text: String, val icon: ImageVector? = null, val emphasized: Boolean = false)

/** Surface of an [AppHoverCard] in the current theme. */
@Immutable
internal data class HoverCardStyle(val shape: Shape, val fill: Color, val border: ContainerBorder?, val shadow: ShadowSpec) {
    /** Solid colour behind the content, for [LocalContainerColor] and contrast checks. */
    val containerColor: Color get() = fill.copy(alpha = 1f)
}

@Composable
internal fun hoverCardStyle(): HoverCardStyle {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val fill = when (tokens.traits.cardFill) {
        CardFill.Frosted -> c.surface.copy(alpha = 0.96f)
        CardFill.Outline -> c.background
        CardFill.Solid -> c.surface
    }
    // A floating card needs an edge: the theme's border, else a hairline where nothing else
    // (a shadow) sets it apart from the page.
    val border = cardBorder() ?: if (tokens.shadow == ShadowSpec.None || tokens.traits.cardFill == CardFill.Outline) {
        ContainerBorder(1.dp, c.outlineVariant)
    } else {
        null
    }
    return HoverCardStyle(tokens.shapes.card, fill, border, tokens.shadow)
}

/**
 * The floating details card of [HoverCardBox]: [title] (e.g. an alarm's time), an optional
 * [subtitle] and [lines] on the theme's surface, with its border, shape and elevation. A line
 * wraps up to three times; lines that do not fit the height the card is given (large text, a
 * row near the middle of the screen) are summed up as "+N more", in [numerals].
 */
@Composable
fun AppHoverCard(
    title: String,
    lines: List<HoverCardLine>,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    numerals: NumeralStyle = NumeralStyle.ARABIC,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val style = hoverCardStyle()
    val accent = ColorContrast.ensure(c.primary, style.containerColor, 4.5f)
    Box(
        modifier
            .widthIn(min = HoverCardDefaults.MinWidth, max = HoverCardDefaults.MaxWidth)
            .themedContainer(style.shape, SolidColor(style.fill), style.border, style.shadow)
            // One item for screen readers (the row it belongs to says the essentials anyway).
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides c.onSurface,
            LocalContainerColor provides style.containerColor,
        ) {
            HoverCardColumn(
                header = { HoverCardHeader(title, subtitle) },
                lines = lines,
                line = { HoverCardLineRow(it, accent) },
                more = { hidden -> HoverCardMore(hidden, numerals) },
            )
        }
    }
}

@Composable
private fun HoverCardHeader(title: String, subtitle: String?) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    Column {
        Text(
            text = if (tokens.traits.bracketedLabels) "> $title" else title,
            style = tokens.typography.titleLarge.forText(title).let {
                if (tokens.traits.textGlow) it.copy(shadow = glowShadow(c.glow, 14f)) else it
            },
            color = c.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = tokens.typography.bodyMedium.forText(subtitle),
                color = c.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(tokens.spacing.sm))
        AppDivider()
    }
}

@Composable
private fun HoverCardLineRow(line: HoverCardLine, accent: Color) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val base = tokens.typography.bodyMedium.forText(line.text)
    val style = if (line.emphasized) base.copy(fontWeight = FontWeight.Medium) else base
    // The icon sits on the first line of text at every font size.
    val firstLine = with(LocalDensity.current) { firstLineHeight(style) }
    Row {
        if (line.icon != null) {
            Box(Modifier.height(firstLine), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = line.icon,
                    contentDescription = null,
                    tint = if (line.emphasized) accent else c.onSurfaceVariant,
                    modifier = Modifier.size((firstLine * 0.85f).coerceIn(16.dp, 24.dp)),
                )
            }
            Spacer(Modifier.width(tokens.spacing.sm + 2.dp))
        }
        Text(
            text = line.text,
            style = style,
            color = if (line.emphasized) accent else c.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun Density.firstLineHeight(style: TextStyle): Dp = when {
    style.lineHeight.isSp -> style.lineHeight.toDp()
    style.fontSize.isSp -> (style.fontSize * 1.4f).toDp()
    else -> 20.dp
}

@Composable
private fun HoverCardMore(hidden: Int, numerals: NumeralStyle) {
    val text = LocalizedFormat.digits(pluralStringResource(R.plurals.ds_hover_card_more, hidden, hidden), numerals)
    Text(
        text = text,
        style = AppTheme.typography.labelLarge.forText(text),
        color = AppTheme.colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private enum class HoverSlot { Header, MoreProbe, More }

/**
 * [header], then as many [lines] as the height allows; when some do not fit, [more] tells how
 * many are left out. Without a height limit every line shows.
 */
@Composable
private fun HoverCardColumn(
    header: @Composable () -> Unit,
    lines: List<HoverCardLine>,
    line: @Composable (HoverCardLine) -> Unit,
    more: @Composable (Int) -> Unit,
) {
    val tokens = AppTheme.tokens
    val headerGap = tokens.spacing.sm
    val lineGap = tokens.spacing.xs + 2.dp
    SubcomposeLayout { constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val head = subcompose(HoverSlot.Header, header).map { it.measure(loose) }
        val rows = lines.mapIndexed { index, item ->
            subcompose(index) { line(item) }.map { it.measure(loose) }
        }
        val headHeight = head.sumOf { it.height }
        val headerGapPx = headerGap.roundToPx()
        val lineGapPx = lineGap.roundToPx()
        // Height of the first n lines below the header (gaps included).
        fun linesHeight(n: Int): Int = if (n == 0) 0 else headerGapPx + rows.take(n).sumOf { r -> r.sumOf { it.height } } + (n - 1) * lineGapPx
        fun moreGap(n: Int): Int = if (n == 0) headerGapPx else lineGapPx

        var shown = rows.size
        var moreRow: List<Placeable> = emptyList()
        if (constraints.hasBoundedHeight && headHeight + linesHeight(rows.size) > constraints.maxHeight) {
            // The "+N more" line is as tall for any N; measure it once with the largest N.
            val probe = subcompose(HoverSlot.MoreProbe) { more(rows.size) }.map { it.measure(loose) }.sumOf { it.height }
            shown = (rows.size - 1 downTo 0).firstOrNull { n ->
                headHeight + linesHeight(n) + moreGap(n) + probe <= constraints.maxHeight
            } ?: 0
            moreRow = subcompose(HoverSlot.More) { more(rows.size - shown) }.map { it.measure(loose) }
        }
        val visible = rows.take(shown)
        val width = (head.map { it.width } + visible.flatten().map { it.width } + moreRow.map { it.width })
            .maxOrNull()
            ?.coerceIn(constraints.minWidth, constraints.maxWidth)
            ?: constraints.minWidth
        val moreHeight = if (moreRow.isEmpty()) 0 else moreGap(shown) + moreRow.sumOf { it.height }
        val height = (headHeight + linesHeight(shown) + moreHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var y = 0
            head.forEach {
                it.place(0, y)
                y += it.height
            }
            visible.forEachIndexed { index, row ->
                y += if (index == 0) headerGapPx else lineGapPx
                row.forEach { it.place(0, y) }
                y += row.sumOf { it.height }
            }
            if (moreRow.isNotEmpty()) {
                y += moreGap(shown)
                moreRow.forEach { it.place(0, y) }
            }
        }
    }
}
