package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.ContainerBorder
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** How far the thumb must travel before letting go confirms. */
internal const val SLIDE_CONFIRM_FRACTION = 0.82f

/** A confirmed slide that did not lead anywhere springs back after this. */
private const val RETRY_AFTER_MILLIS = 2_500L

/**
 * A slide-to-confirm track ("Slide to dismiss") in the theme's button shape and colours.
 * Letting go past [SLIDE_CONFIRM_FRACTION] confirms; otherwise the thumb springs back.
 * TalkBack users confirm with a double tap ("Slide to dismiss, button, double-tap to dismiss").
 */
@Composable
internal fun SlideToConfirm(
    text: String,
    actionLabel: String,
    icon: ImageVector,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()
    val confirm by rememberUpdatedState(onConfirmed)
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val height = if (tokens.largeButtons) 92.dp else 80.dp
    val inset = 6.dp
    val thumbSize = height - inset * 2
    var trackWidth by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(0f) }
    var confirmed by remember { mutableStateOf(false) }
    val travel = with(density) { (trackWidth - (thumbSize + inset * 2).toPx()).coerceAtLeast(0f) }
    val fraction = if (travel > 0f) (offset / travel).coerceIn(0f, 1f) else 0f

    val border = if (tokens.border.isVisible) ContainerBorder(tokens.border.width, tokens.border.color) else ContainerBorder(1.dp, c.outline)
    // Normally the screen moves on at once; if it does not (the alarm refused), let the user retry.
    LaunchedEffect(confirmed) {
        if (!confirmed) return@LaunchedEffect
        delay(RETRY_AFTER_MILLIS)
        animate(offset, 0f, animationSpec = tokens.motion.spec(tokens.motion.shortMillis)) { value, _ -> offset = value }
        confirmed = false
    }
    val dragState = rememberDraggableState { delta ->
        if (!confirmed) offset = (offset + if (rtl) -delta else delta).coerceIn(0f, travel)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { trackWidth = it.width }
            .themedContainer(tokens.shapes.button, c.surfaceVariant, border, ShadowSpec.None)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = text
                onClick(label = actionLabel) {
                    confirm()
                    true
                }
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStopped = {
                    if (travel > 0f && offset >= travel * SLIDE_CONFIRM_FRACTION) {
                        confirmed = true
                        offset = travel
                        haptics.confirm()
                        confirm()
                    } else {
                        val from = offset
                        scope.launch {
                            animate(from, 0f, animationSpec = tokens.motion.spec(tokens.motion.shortMillis)) { value, _ -> offset = value }
                        }
                    }
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = tokens.typography.button.forScript(text),
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = thumbSize + inset * 3, end = tokens.spacing.lg)
                .alpha((1f - fraction * 1.6f).coerceIn(0f, 1f)),
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
                .padding(inset)
                .size(thumbSize)
                .themedContainer(tokens.shapes.button, c.primary, null, tokens.smallShadow),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(if (tokens.largeButtons) 34.dp else 30.dp))
        }
    }
}
