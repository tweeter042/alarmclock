package io.github.tweeter042.alarmclock.feature.sleep.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec

/** From this font scale on, side-by-side layouts stack vertically. */
internal const val LARGE_FONT_SCALE = 1.5f

@Composable
internal fun isLargeFont(): Boolean = LocalDensity.current.fontScale >= LARGE_FONT_SCALE

/** Thai is never letter-spaced or slanted (tracking separates tone marks from their consonants). */
internal fun TextStyle.thaiSafe(text: String): TextStyle =
    if (text.any { it in '฀'..'๿' }) copy(letterSpacing = TextUnit.Unspecified, fontStyle = FontStyle.Normal) else this

/**
 * A screen of this module: One UI large title over a scrolling list with the page margins.
 * Top-level (no [onBack]) or a sub-screen with a back button.
 */
@Composable
internal fun SleepScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    testTag: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    content: LazyListScope.() -> Unit,
) {
    val spacing = AppTheme.spacing
    AppScaffold(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        navigationIcon = onBack?.let { back -> { AppBackButton(onClick = back) } },
        actions = actions,
        bottomBar = bottomBar,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            contentPadding = PaddingValues(
                start = spacing.screen,
                end = spacing.screen,
                top = padding.calculateTopPadding() + spacing.sm,
                bottom = padding.calculateBottomPadding() + spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.gutter),
            content = content,
        )
    }
}

/** A titled group of rows in one card. Rows bring their own horizontal padding. */
@Composable
internal fun Group(
    title: String?,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) SectionHeader(title)
        AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = AppTheme.spacing.xs), content = content)
        if (footer != null) HelpText(footer, Modifier.padding(top = AppTheme.spacing.xs))
    }
}

@Composable
internal fun GroupDivider() {
    AppDivider(Modifier.padding(horizontal = AppTheme.spacing.lg))
}

/** Supporting text under a control or a group. */
@Composable
internal fun HelpText(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val tokens = AppTheme.tokens
    Text(
        text = text,
        style = tokens.typography.bodySmall.thaiSafe(text),
        color = if (color == Color.Unspecified) tokens.colors.onSurfaceVariant else color,
        modifier = modifier.padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.xs),
    )
}

/** A label above a control inside a group. */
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

/**
 * A card title with an optional trailing element (a source label, a total). At large font sizes
 * the trailing element moves under the title instead of squeezing it.
 */
@Composable
internal fun CardTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    val tokens = AppTheme.tokens
    val title = @Composable { m: Modifier ->
        Text(
            text = text,
            style = tokens.typography.titleMedium.thaiSafe(text),
            color = LocalContentColor.current,
            modifier = m.semantics { heading() },
        )
    }
    if (trailing != null && isLargeFont()) {
        Column(modifier.fillMaxWidth()) {
            title(Modifier)
            Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
    } else {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            title(Modifier.weight(1f))
            if (trailing != null) {
                Spacer(Modifier.width(tokens.spacing.sm))
                trailing()
            }
        }
    }
}

/** A card with an icon, a title and a paragraph (tips, prompts, notes). */
@Composable
internal fun InfoCard(
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    icon: ImageVector = AppIcons.Info,
    variant: AppCardVariant = AppCardVariant.Default,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val tokens = AppTheme.tokens
    AppCard(modifier = modifier.fillMaxWidth(), variant = variant) {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.semantics(mergeDescendants = true) {}) {
            LeadingIcon(icon)
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
                if (body != null) {
                    Text(body, style = tokens.typography.bodyMedium.thaiSafe(body), color = LocalContentColor.current.copy(alpha = 0.85f))
                }
            }
        }
        if (actions != null) ButtonRow(Modifier.padding(top = tokens.spacing.md), content = actions)
    }
}

/** Buttons side by side, wrapping onto the next line when they do not fit (large fonts, Thai). */
@Composable
internal fun ButtonRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val spacing = AppTheme.spacing
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        content = { content() },
    )
}

/** A small tinted pill (status, "best" badge). */
@Composable
internal fun Pill(text: String, modifier: Modifier = Modifier, emphasized: Boolean = true, icon: ImageVector? = null) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val fill = if (emphasized) c.primaryContainer else c.surfaceVariant
    val content = if (emphasized) c.onPrimaryContainer else c.onSurfaceVariant
    Row(
        modifier = modifier
            .themedContainer(tokens.shapes.chip, SolidColor(fill), null, ShadowSpec.None)
            .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
        Text(text, style = tokens.typography.labelMedium.thaiSafe(text), color = content, maxLines = 1)
    }
}

/** A coloured dot (chart legends). */
@Composable
internal fun LegendDot(color: Color, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    Box(modifier.size(size).themedContainer(AppTheme.shapes.badge, SolidColor(color), null, ShadowSpec.None))
}
