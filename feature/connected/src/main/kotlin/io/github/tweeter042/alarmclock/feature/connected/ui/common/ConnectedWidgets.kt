package io.github.tweeter042.alarmclock.feature.connected.ui.common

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.ClipData
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.LocalContainerColor
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.connected.R

/** Thai is never letter-spaced or slanted (tracking separates tone marks from their consonants). */
internal fun TextStyle.thaiSafe(text: String): TextStyle =
    if (text.any { it in '฀'..'๿' }) copy(letterSpacing = TextUnit.Unspecified, fontStyle = FontStyle.Normal) else this

/**
 * Every screen of this module: the One UI large collapsing title, a back button and a scrolling
 * list with the page margins.
 */
@Composable
internal fun ConnectedScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    snackbarHostState: SnackbarHostState? = null,
    listState: LazyListState = rememberLazyListState(),
    testTag: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val spacing = AppTheme.spacing
    AppScaffold(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        navigationIcon = onBack?.let { back -> { AppBackButton(onClick = back) } },
        actions = actions,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            contentPadding = PaddingValues(
                start = spacing.screen,
                end = spacing.screen,
                top = padding.calculateTopPadding() + spacing.sm,
                bottom = padding.calculateBottomPadding() + spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.gutter),
            content = content,
        )
    }
}

/** A titled group of rows in one card. Rows bring their own padding; separate them with [GroupDivider]. */
@Composable
internal fun Group(
    title: String?,
    modifier: Modifier = Modifier,
    footer: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) SectionHeader(title, Modifier.semantics { heading() }, action = action)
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

/** A paragraph inside a group card. */
@Composable
internal fun BodyText(text: String, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    Text(
        text = text,
        style = tokens.typography.bodyMedium.thaiSafe(text),
        color = LocalContentColor.current.copy(alpha = 0.85f),
        modifier = modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm),
    )
}

/** Buttons that wrap onto more lines with long (Thai) labels or large fonts. */
@Composable
internal fun ButtonRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val spacing = AppTheme.spacing
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) { content() }
}

/** A card with an icon, a title and a paragraph (intro, tips, warnings). */
@Composable
internal fun InfoCard(
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    icon: ImageVector = AppIcons.Info,
    variant: AppCardVariant = AppCardVariant.Default,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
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
        if (actions != null) {
            Spacer(Modifier.size(tokens.spacing.md))
            actions()
        }
    }
}

/** The colour family of a status. */
internal enum class StatusTone { GOOD, WARNING, ERROR, NEUTRAL }

/** [tone]'s colour, adjusted to stay visible on the current container. */
@Composable
@ReadOnlyComposable
internal fun toneColor(tone: StatusTone, minRatio: Float = 3f): Color {
    val c = AppTheme.colors
    val base = when (tone) {
        StatusTone.GOOD -> c.success
        StatusTone.WARNING -> c.warning
        StatusTone.ERROR -> c.error
        StatusTone.NEUTRAL -> c.onSurfaceVariant
    }
    val container = LocalContainerColor.current.takeIf { it != Color.Unspecified } ?: c.background
    return ColorContrast.ensure(base, container, minRatio)
}

@Composable
@ReadOnlyComposable
internal fun StatusTone.icon(): ImageVector = when (this) {
    StatusTone.GOOD -> AppIcons.CheckCircle
    StatusTone.WARNING -> AppIcons.Warning
    StatusTone.ERROR -> AppIcons.Error
    StatusTone.NEUTRAL -> AppIcons.Info
}

/** A compact filled label ("Connected") in a status colour. */
@Composable
internal fun StatusPill(text: String, tone: StatusTone, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val fill = when (tone) {
        StatusTone.GOOD -> c.success
        StatusTone.WARNING -> c.warning
        StatusTone.ERROR -> c.error
        StatusTone.NEUTRAL -> c.surfaceVariant
    }
    val ink = ColorContrast.bestOn(fill, listOf(c.onPrimary, c.onError, c.onBackground, c.background, c.onSurface, c.surface))
    Box(
        modifier = modifier
            .heightIn(min = 24.dp)
            .widthIn(min = 32.dp)
            .themedContainer(tokens.shapes.badge, SolidColor(fill), null, ShadowSpec.None)
            .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = tokens.typography.labelMedium.thaiSafe(text), color = ink, maxLines = 2)
    }
}

/**
 * The headline row of a status group: an icon in the tone's colour, a title and detail lines,
 * and a pill with the short status.
 */
@Composable
internal fun StatusHeader(
    title: String,
    pill: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    details: List<String> = emptyList(),
    icon: ImageVector = tone.icon(),
) {
    val tokens = AppTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = toneColor(tone), modifier = Modifier.padding(top = 2.dp).size(28.dp))
        Spacer(Modifier.width(tokens.spacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
            Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
            StatusPill(pill, tone)
            details.forEach { line ->
                Text(line, style = tokens.typography.bodyMedium.thaiSafe(line), color = tokens.colors.onSurfaceVariant)
            }
        }
    }
}

/** Numbered how-to steps. */
@Composable
internal fun Steps(steps: List<String>, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val f = rememberUiFormatters()
    Column(modifier.fillMaxWidth().padding(vertical = tokens.spacing.xs)) {
        steps.forEachIndexed { index, step ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    Modifier
                        .heightIn(min = 28.dp)
                        .widthIn(min = 28.dp)
                        .themedContainer(tokens.shapes.badge, SolidColor(c.primaryContainer), null, ShadowSpec.None)
                        .padding(horizontal = tokens.spacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(f.time.number(index + 1), style = tokens.typography.labelLarge, color = c.onPrimaryContainer)
                }
                Spacer(Modifier.width(tokens.spacing.md))
                Text(
                    step,
                    style = tokens.typography.bodyMedium.thaiSafe(step),
                    color = LocalContentColor.current,
                    modifier = Modifier.weight(1f).padding(top = 3.dp),
                )
            }
        }
    }
}

/** A command or value to copy (e.g. `adb install …`), in a tinted box with a copy button. */
@Composable
internal fun CopyLine(text: String, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.xs)
            .themedContainer(tokens.shapes.field, SolidColor(c.surfaceVariant), null, ShadowSpec.None)
            .padding(start = tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = tokens.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.weight(1f).padding(vertical = tokens.spacing.sm))
        CopyButton(text)
    }
}

/** Copies [text] to the clipboard. */
@Composable
internal fun CopyButton(text: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    AppIconButton(
        icon = AppIcons.Copy,
        contentDescription = stringResource(R.string.conn_copy_description, text),
        onClick = { scope.launch { runCatching { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(text, text))) } } },
    )
}

/**
 * True at large font scales (dynamic type, plus the app's own text size): buttons then go under
 * the text of a row instead of squeezing it from the side.
 */
@Composable
@ReadOnlyComposable
internal fun isLargeFont(): Boolean = androidx.compose.ui.platform.LocalDensity.current.fontScale >= LARGE_FONT_SCALE

private const val LARGE_FONT_SCALE = 1.5f

/** Buttons under a list row's text, lined up with it (past the 40 dp leading icon). */
@Composable
internal fun RowButtons(content: @Composable () -> Unit) {
    ButtonRow(Modifier.padding(start = 40.dp + AppTheme.spacing.lg), content = content)
}

/** Trailing small spacer used between stacked groups inside a card. */
@Composable
internal fun GroupSpacer(height: Dp = AppTheme.spacing.xs) {
    Spacer(Modifier.size(height))
}
