package io.github.tweeter042.alarmclock.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.LocalContainerColor
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.feature.settings.R
import kotlin.math.roundToInt

/**
 * Lets a horizontally scrolling row reach the screen edges from inside the padded settings list
 * (carousels in One UI scroll edge to edge). Give the row a matching horizontal content padding.
 */
internal fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val extra = horizontal.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + 2 * extra, maxWidth = constraints.maxWidth + 2 * extra),
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

/** Thai is never letter-spaced or slanted (tracking separates tone marks from their consonants). */
internal fun TextStyle.thaiSafe(text: String): TextStyle =
    if (text.any { it in '฀'..'๿' }) copy(letterSpacing = TextUnit.Unspecified, fontStyle = FontStyle.Normal) else this

/**
 * A titled group of rows in one card (One UI style). Rows bring their own horizontal padding;
 * separate them with [GroupDivider]. [footer] explains the group below the card.
 */
@Composable
internal fun SettingsGroup(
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

/** The divider between rows of a [SettingsGroup]. */
@Composable
internal fun GroupDivider() {
    AppDivider(Modifier.padding(horizontal = AppTheme.spacing.lg))
}

/** Supporting text (under a control or a group). */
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

/** A small label above a control inside a group. */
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

/** A card with an icon, a title and a paragraph (tips, notes, warnings). */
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
enum class StatusTone { GOOD, WARNING, ERROR, NEUTRAL }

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
    StatusTone.NEUTRAL -> AppIcons.Help
}

/** A status icon in its tone colour. */
@Composable
internal fun StatusIcon(tone: StatusTone, contentDescription: String?, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Icon(tone.icon(), contentDescription = contentDescription, tint = toneColor(tone), modifier = modifier.size(size))
}

/** A compact filled label ("92 %", "Done") in a status colour. */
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
        Text(text, style = tokens.typography.labelMedium.thaiSafe(text), color = ink, maxLines = 1)
    }
}

/** Numbered instructions ("1. Open Settings › Battery."). */
@Composable
internal fun NumberedSteps(steps: List<String>, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    val formatters = io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
        steps.forEachIndexed { index, step ->
            val number = formatters.time.number(index + 1)
            val spoken = stringResource(R.string.settings_step_spoken, number, step)
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.clearAndSetSemantics { contentDescription = spoken }) {
                // Grows with the text (large font sizes), never smaller than 26 dp.
                Box(
                    Modifier
                        .widthIn(min = 26.dp)
                        .heightIn(min = 26.dp)
                        .themedContainer(tokens.shapes.iconContainer, SolidColor(tokens.colors.primaryContainer), null, ShadowSpec.None)
                        .padding(horizontal = tokens.spacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(number, style = tokens.typography.labelLarge, color = tokens.colors.onPrimaryContainer)
                }
                Spacer(Modifier.width(tokens.spacing.md))
                Text(
                    text = step,
                    style = tokens.typography.bodyMedium.thaiSafe(step),
                    color = LocalContentColor.current,
                    modifier = Modifier.weight(1f).padding(top = 2.dp),
                )
            }
        }
    }
}

/**
 * An integer slider with a label and a formatted value. The slider is controlled, so the label
 * always describes [value].
 */
@Composable
internal fun IntSlider(
    label: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    valueLabel: (Int) -> String,
    modifier: Modifier = Modifier,
    step: Int = 1,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val count = (range.last - range.first) / step
    val current = value.coerceIn(range)
    val currentLabel = valueLabel(current)
    AppSlider(
        value = current.toFloat(),
        onValueChange = { raw ->
            val snapped = (range.first + ((raw - range.first) / step).roundToInt() * step).coerceIn(range)
            if (snapped != value) onValueChange(snapped)
        },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (count - 1).coerceAtLeast(0),
        label = label,
        valueLabel = { currentLabel },
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        modifier = modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm),
    )
}
