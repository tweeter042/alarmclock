package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme

/**
 * The frame of every full-screen ring state: the theme's (animated) background, system-bar
 * insets, the information in the upper part and the actions in the reachable lower part (One UI).
 * The information scrolls when it does not fit (200 % text, short windows); the actions never do.
 * In a short landscape window both sit side by side.
 *
 * [paneTitle] is announced by TalkBack whenever the state changes ("Wake up. Alarm ringing.").
 */
@Composable
internal fun RingLayout(
    paneTitle: String,
    modifier: Modifier = Modifier,
    animatedBackground: Boolean = true,
    top: @Composable ColumnScope.() -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
) {
    val spacing = AppTheme.spacing
    ThemedBackground(modifier.fillMaxSize().semantics { this.paneTitle = paneTitle }, animated = animatedBackground) {
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
            val sideBySide = maxWidth > maxHeight && maxHeight < 560.dp
            if (sideBySide) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = spacing.xl, vertical = spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CenteredScroll(Modifier.weight(1f).fillMaxHeight(), top)
                    Spacer(Modifier.width(spacing.xl))
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                        content = actions,
                    )
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = spacing.screen + spacing.xs)) {
                    CenteredScroll(Modifier.weight(1f).fillMaxWidth(), top)
                    Column(
                        Modifier.fillMaxWidth().padding(top = spacing.lg, bottom = spacing.xl),
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                        content = actions,
                    )
                }
            }
        }
    }
}

/** Centres [content] vertically while it fits; scrolls once it does not. */
@Composable
private fun CenteredScroll(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier) {
        val viewport = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = viewport).padding(vertical = AppTheme.spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm, Alignment.CenterVertically),
                content = content,
            )
        }
    }
}

/** A big, centred title (heading for TalkBack). */
@Composable
internal fun RingTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AppTheme.typography.headlineMedium.forScript(text),
        color = AppTheme.colors.onBackground,
        textAlign = TextAlign.Center,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().semantics { heading() },
    )
}

/** A secondary, centred line under the title. */
@Composable
internal fun RingSubtitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AppTheme.typography.titleMedium.forScript(text),
        color = AppTheme.colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}

/** A small caption in the action area ("2 snoozes left", why snooze is off). */
@Composable
internal fun RingCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AppTheme.typography.bodyMedium.forScript(text),
        color = AppTheme.colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}

/** An icon with a short label, centred (ring kind, missions, weather). */
@Composable
internal fun IconLine(icon: ImageVector, text: String, modifier: Modifier = Modifier, emphasis: Boolean = false) {
    val c = AppTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, contentDescription = null, tint = if (emphasis) c.primary else c.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(AppTheme.spacing.sm))
        Text(
            text = text,
            style = (if (emphasis) AppTheme.typography.labelLarge else AppTheme.typography.bodyMedium).forScript(text),
            color = if (emphasis) c.primary else c.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Hosts a big clock at font scale 1. Big clocks are sized in dp (core:designsystem ClockSize)
 * but ClockDisplay derives its AM/PM label size in sp from the digits, which Android's
 * non-linear font scaling blows up at 200 % text until the label no longer fits ("A" instead of
 * "AM"). The clock is already huge, so it simply keeps its designed proportions.
 */
@Composable
internal fun DpSizedClock(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f), content = content)
}
