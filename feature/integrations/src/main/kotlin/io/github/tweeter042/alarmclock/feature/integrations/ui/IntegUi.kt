package io.github.tweeter042.alarmclock.feature.integrations.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.LocalContainerColor
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.component.themedContainer
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.theme.ShadowSpec
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.integrations.R
import io.github.tweeter042.alarmclock.feature.integrations.weather.Temperatures
import kotlin.math.roundToInt

/**
 * Every integrations screen: the One UI large collapsing title, a back button, a scrolling list
 * with the page margins and an optional bottom bar for the primary action (lower half of the
 * screen). [testTag] tags the list (tests scroll it).
 */
@Composable
internal fun IntegScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    snackbarHostState: SnackbarHostState? = null,
    listState: LazyListState = rememberLazyListState(),
    testTag: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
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
        floatingActionButton = floatingActionButton,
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
                bottom = padding.calculateBottomPadding() + spacing.xxl + FAB_CLEARANCE,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.gutter),
            content = content,
        )
    }
}

/** An extended FAB shows its label only while the list is at its top (One UI). */
@Composable
internal fun rememberFabExpanded(listState: LazyListState): Boolean {
    val expanded by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    return expanded
}

/** Room under the last list item so the FAB never covers it. */
private val FAB_CLEARANCE = 72.dp

/** The bar with the screen's primary action (Save), at the bottom of the screen, above the keyboard. */
@Composable
internal fun BottomActionBar(content: @Composable RowScope.() -> Unit) {
    val tokens = AppTheme.tokens
    Column(
        Modifier
            .fillMaxWidth()
            .background(tokens.colors.bar)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
    ) {
        AppDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Thai is never letter-spaced or slanted (tracking separates tone marks from their consonants). */
internal fun TextStyle.thaiSafe(text: String): TextStyle =
    if (text.any { it in '฀'..'๿' }) copy(letterSpacing = TextUnit.Unspecified, fontStyle = FontStyle.Normal) else this

/** A titled group of rows in one card (One UI). Separate rows with [GroupDivider]. */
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

/** Padding for controls placed directly inside a [Group] (fields, sliders, segmented buttons). */
@Composable
@ReadOnlyComposable
internal fun groupContentPadding(): PaddingValues = PaddingValues(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm)

/** A card with an icon, a title and a paragraph (tips, notes, warnings) and optional actions. */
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

/** A status line: icon in the tone colour and text. */
@Composable
internal fun StatusLine(text: String, tone: StatusTone, modifier: Modifier = Modifier) {
    val tokens = AppTheme.tokens
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(tone.icon(), contentDescription = null, tint = toneColor(tone), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(tokens.spacing.md))
        Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = tokens.colors.onSurface, modifier = Modifier.weight(1f))
    }
}

/** A compact filled label (source badges, "Holidays"). */
@Composable
internal fun Pill(text: String, modifier: Modifier = Modifier, emphasized: Boolean = false) {
    val tokens = AppTheme.tokens
    val c = tokens.colors
    val fill = if (emphasized) c.primaryContainer else c.surfaceVariant
    val ink = if (emphasized) c.onPrimaryContainer else ColorContrast.bestOn(fill, listOf(c.onSurfaceVariant, c.onSurface, c.onBackground))
    Box(
        modifier = modifier
            .heightIn(min = 22.dp)
            .widthIn(min = 28.dp)
            .themedContainer(tokens.shapes.badge, SolidColor(fill), null, ShadowSpec.None)
            .padding(horizontal = tokens.spacing.sm, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = tokens.typography.labelSmall.thaiSafe(text), color = ink, maxLines = 1)
    }
}

/**
 * A row for an optional time of day: the value in the accent colour (or [emptyText]), a tap opens
 * the picker, and a clear button removes the value.
 */
@Composable
internal fun OptionalTimeRow(
    title: String,
    time: AlarmTime?,
    emptyText: String,
    formatters: UiFormatters,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = AppIcons.Schedule,
    enabled: Boolean = true,
) {
    AppListItem(
        headline = title,
        supporting = time?.let { formatters.time.time(it) } ?: emptyText,
        supportingColor = if (time != null) readableAccent() else Color.Unspecified,
        leadingIcon = icon,
        onClick = onPick,
        enabled = enabled,
        modifier = modifier,
        trailing = if (time != null && enabled) {
            {
                io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton(
                    icon = AppIcons.Close,
                    contentDescription = stringResource(R.string.integ_clear),
                    onClick = onClear,
                )
            }
        } else {
            null
        },
    )
}

// --- weather presentation -------------------------------------------------------------------------

@StringRes
internal fun WeatherCondition.labelRes(): Int = when (this) {
    WeatherCondition.CLEAR -> R.string.integ_condition_clear
    WeatherCondition.PARTLY_CLOUDY -> R.string.integ_condition_partly_cloudy
    WeatherCondition.CLOUDY -> R.string.integ_condition_cloudy
    WeatherCondition.FOG -> R.string.integ_condition_fog
    WeatherCondition.DRIZZLE -> R.string.integ_condition_drizzle
    WeatherCondition.RAIN -> R.string.integ_condition_rain
    WeatherCondition.HEAVY_RAIN -> R.string.integ_condition_heavy_rain
    WeatherCondition.THUNDERSTORM -> R.string.integ_condition_thunderstorm
    WeatherCondition.SNOW -> R.string.integ_condition_snow
    WeatherCondition.UNKNOWN -> R.string.integ_condition_unknown
}

@Composable
@ReadOnlyComposable
internal fun WeatherCondition.icon(isDay: Boolean = true): ImageVector = when (this) {
    WeatherCondition.CLEAR -> if (isDay) AppIcons.Sun else AppIcons.Night
    WeatherCondition.PARTLY_CLOUDY -> AppIcons.Cloudy
    WeatherCondition.CLOUDY, WeatherCondition.FOG -> AppIcons.Cloud
    WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> AppIcons.Rain
    WeatherCondition.THUNDERSTORM -> AppIcons.Thunderstorm
    WeatherCondition.SNOW -> AppIcons.Snow
    WeatherCondition.UNKNOWN -> AppIcons.Temperature
}

/** "31 °C" in the user's unit and numerals. */
@Composable
internal fun temperatureText(celsius: Double, unit: TemperatureUnit, formatters: UiFormatters): String {
    val value = formatters.time.number(Temperatures.rounded(celsius, unit))
    return when (unit) {
        TemperatureUnit.CELSIUS -> stringResource(R.string.integ_temp_c, value)
        TemperatureUnit.FAHRENHEIT -> stringResource(R.string.integ_temp_f, value)
    }
}

/** "31°" (unit shown elsewhere). */
@Composable
internal fun degreesText(celsius: Double, unit: TemperatureUnit, formatters: UiFormatters): String =
    stringResource(R.string.integ_temp_degrees, formatters.time.number(Temperatures.rounded(celsius, unit)))

/** "500 m", "1.5 km" with the user's numerals. */
@Composable
internal fun distanceText(meters: Int, formatters: UiFormatters): String = formatDistance(meters, formatters, LocalResources.current)

/** [distanceText] outside composition (slider value labels). */
internal fun formatDistance(meters: Int, formatters: UiFormatters, resources: Resources): String =
    if (meters < 1000) {
        resources.getString(R.string.integ_distance_m, formatters.time.number(meters))
    } else {
        val km = (meters / 100.0).roundToInt() / 10.0
        val text = if (km % 1.0 == 0.0) km.toInt().toString() else km.toString()
        resources.getString(R.string.integ_distance_km, formatters.time.localize(text))
    }

/** A small dot of the given size in [color] (calendar colours). */
@Composable
internal fun ColorDot(color: Color, size: Dp = 12.dp) {
    Box(Modifier.size(size).themedContainer(AppTheme.shapes.badge, SolidColor(color), null, ShadowSpec.None))
}
