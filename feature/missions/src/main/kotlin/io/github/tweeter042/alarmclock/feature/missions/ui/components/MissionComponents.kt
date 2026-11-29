package io.github.tweeter042.alarmclock.feature.missions.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.feature.missions.R
import kotlin.math.roundToInt

/**
 * Top of every mission: the type icon, what to do ([title]), how far along the user is
 * ([progressLabel], [progress] 0..1) and an optional [detail] line.
 */
@Composable
internal fun MissionHeader(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    progressLabel: String? = null,
    progress: Float? = null,
    detail: String? = null,
) {
    val tokens = AppTheme.tokens
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(icon)
            Spacer(Modifier.width(tokens.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = tokens.typography.titleLarge,
                    color = tokens.colors.onBackground,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (progressLabel != null) {
                    Text(
                        text = progressLabel,
                        style = tokens.typography.bodyMedium,
                        color = tokens.colors.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
        if (progress != null) {
            Spacer(Modifier.height(tokens.spacing.md))
            AppLinearProgress(progress = progress.coerceIn(0f, 1f))
        }
        if (detail != null) {
            Spacer(Modifier.height(tokens.spacing.sm))
            Text(detail, style = tokens.typography.bodyMedium, color = tokens.colors.onSurfaceVariant)
        }
    }
}

/**
 * A feedback line ("Not quite — here is a new one") announced by TalkBack. [error] colours it
 * with the theme's error colour, otherwise the success colour.
 */
@Composable
internal fun FeedbackText(text: String?, error: Boolean, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Box(modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive }, contentAlignment = Alignment.Center) {
        Text(
            text = text.orEmpty(),
            style = AppTheme.typography.titleMedium,
            color = if (error) c.error else c.onBackground,
            textAlign = TextAlign.Center,
            minLines = 1,
            maxLines = 3,
        )
    }
}

/**
 * A column that fills the height it is given and scrolls when its content is taller (200 % text
 * in a short window). It then starts at the bottom, so the buttons there are on screen and the
 * text above is a scroll away. While everything fits, weighted children share the free space as
 * in a plain column. [contentPadding] scrolls with the content.
 */
@Composable
internal fun FitOrScrollColumn(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier) {
        val minHeight = if (constraints.hasBoundedHeight) maxHeight else 0.dp
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState(), reverseScrolling = true)
                .heightIn(min = minHeight)
                .padding(contentPadding),
            horizontalAlignment = horizontalAlignment,
            content = content,
        )
    }
}

/**
 * Shown instead of a mission that cannot run here (no camera, permission denied, sensor
 * missing, phone not unlocked since a restart): what is wrong, an optional fix ([fixLabel]) and
 * the switch to a math mission, so the alarm can always be stopped.
 */
@Composable
internal fun CapabilityProblem(
    icon: ImageVector,
    title: String,
    message: String,
    onSwitchToMath: () -> Unit,
    modifier: Modifier = Modifier,
    fixLabel: String? = null,
    onFix: (() -> Unit)? = null,
) {
    val tokens = AppTheme.tokens
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
        AppCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
                LeadingIcon(icon)
                Spacer(Modifier.width(tokens.spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(title, style = tokens.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Spacer(Modifier.height(tokens.spacing.xs))
                    Text(message, style = tokens.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(tokens.spacing.xl))
        if (fixLabel != null && onFix != null) {
            AppButton(
                text = fixLabel,
                onClick = onFix,
                variant = AppButtonVariant.Secondary,
                size = AppButtonSize.Large,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(tokens.spacing.md))
        }
        AppButton(
            // With very large text the full label would not fit on the button.
            text = stringResource(
                if (LocalDensity.current.fontScale < COMPACT_LABEL_FONT_SCALE) R.string.mission_escape_switch else R.string.mission_escape_switch_compact,
            ),
            onClick = onSwitchToMath,
            leadingIcon = AppIcons.Math,
            size = AppButtonSize.Large,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** From this font scale on, buttons with long labels use their short form. */
private const val COMPACT_LABEL_FONT_SCALE = 1.5f

/** "Taking a while? Switch to a math mission" — shown above a mission the user is stuck on. */
@Composable
internal fun StuckBanner(onSwitchToMath: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    AppCard(modifier.fillMaxWidth(), variant = AppCardVariant.Emphasis, contentPadding = PaddingValues(tokens.spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Help, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(tokens.spacing.sm))
            Text(
                text = stringResource(R.string.mission_escape_stuck),
                style = tokens.typography.bodyMedium,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.width(tokens.spacing.sm))
            AppButton(
                text = stringResource(R.string.mission_escape_switch_short),
                onClick = onSwitchToMath,
                size = AppButtonSize.Small,
                variant = AppButtonVariant.Primary,
            )
        }
    }
}

/**
 * Horizontal "no" shake for a wrong answer. With reduce motion the element stays put (callers
 * also show the error colour, so the feedback is never motion-only).
 */
@Stable
internal class ShakeController {
    internal val offset = Animatable(0f)

    suspend fun shake(reduceMotion: Boolean) {
        if (reduceMotion) return
        offset.snapTo(0f)
        offset.animateTo(
            targetValue = 0f,
            animationSpec = keyframes {
                durationMillis = SHAKE_MILLIS
                -1f at 50
                1f at 110
                -0.7f at 170
                0.7f at 230
                -0.35f at 290
                0.2f at 350
            },
        )
    }

    private companion object {
        const val SHAKE_MILLIS = 400
    }
}

@Composable
internal fun rememberShakeController(): ShakeController = remember { ShakeController() }

/** Applies [controller]'s shake as a horizontal offset of up to [distance]. */
internal fun Modifier.shakeOffset(controller: ShakeController, distance: Dp = 14.dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {
        placeable.placeRelative((controller.offset.value * distance.toPx()).roundToInt(), 0)
    }
}

/**
 * Reports every press inside this element (without consuming it), e.g. to keep the alarm quiet
 * while the user works on a mission.
 */
@Composable
internal fun Modifier.observePresses(onPress: () -> Unit): Modifier {
    val current by rememberUpdatedState(onPress)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.pressed && !it.previousPressed }) current()
            }
        }
    }
}
