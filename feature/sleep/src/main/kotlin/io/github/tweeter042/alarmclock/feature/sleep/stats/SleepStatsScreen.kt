package io.github.tweeter042.alarmclock.feature.sleep.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.ui.CardTitle
import io.github.tweeter042.alarmclock.feature.sleep.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.sleep.ui.LegendDot
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepIcons
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepScaffold
import io.github.tweeter042.alarmclock.feature.sleep.ui.isLargeFont
import io.github.tweeter042.alarmclock.feature.sleep.ui.rememberSleepChartColors
import io.github.tweeter042.alarmclock.feature.sleep.ui.thaiSafe
import java.time.LocalDate
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

internal class StatsActions(
    val onBack: () -> Unit = {},
    val onPeriod: (StatsPeriod) -> Unit = {},
    val onOpenHealthConnect: () -> Unit = {},
    val onOpenBedtime: () -> Unit = {},
)

/** Sleep duration, wake-up regularity, snoozes and mission time for the last 7 or 30 days. */
@Composable
internal fun SleepStatsScreen(state: StatsUiState, actions: StatsActions, modifier: Modifier = Modifier) {
    val f = rememberUiFormatters()
    SleepScaffold(
        title = stringResource(R.string.sleep_stats_title),
        onBack = actions.onBack,
        modifier = modifier,
        testTag = SleepTestTags.STATS,
    ) {
        item(key = "period") {
            AppSegmentedButtons(
                options = listOf(stringResource(R.string.sleep_stats_week), stringResource(R.string.sleep_stats_month)),
                selectedIndex = state.period.ordinal,
                onSelect = { actions.onPeriod(StatsPeriod.entries[it]) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val stats = state.stats
        when {
            !state.loaded || stats == null -> item(key = "loading") { LoadingState() }
            !stats.hasAnyData -> item(key = "empty") { EmptyStats(state, actions) }
            else -> {
                item(key = "summary") { Summary(stats, f) }
                item(key = "duration") { DurationCard(stats, f) }
                item(key = "wake") { WakeCard(stats, f) }
                item(key = "snoozes") { SnoozeCard(stats, f) }
                item(key = "missions") { MissionCard(stats, f) }
            }
        }
        item(key = "source") {
            InfoCard(
                title = stringResource(R.string.sleep_stats_source_title),
                body = stringResource(R.string.sleep_stats_source_body),
                icon = AppIcons.Health,
                variant = AppCardVariant.Outlined,
            ) {
                AppButton(
                    text = stringResource(R.string.sleep_stats_source_action),
                    onClick = actions.onOpenHealthConnect,
                    variant = AppButtonVariant.Tonal,
                    size = AppButtonSize.Small,
                    leadingIcon = AppIcons.Link,
                )
            }
        }
    }
}

@Composable
private fun EmptyStats(state: StatsUiState, actions: StatsActions) {
    val connect = state.health == HealthLink.NOT_CONNECTED
    AppCard(Modifier.fillMaxWidth()) {
        EmptyState(
            icon = SleepIcons.Stats,
            title = stringResource(R.string.sleep_stats_empty_title),
            body = stringResource(R.string.sleep_stats_empty_body),
            actionLabel = when {
                connect -> stringResource(R.string.sleep_stats_connect)
                !state.bedtimeEnabled -> stringResource(R.string.sleep_stats_set_bedtime)
                else -> null
            },
            onAction = when {
                connect -> actions.onOpenHealthConnect
                !state.bedtimeEnabled -> actions.onOpenBedtime
                else -> null
            },
        )
    }
}

@Composable
private fun Summary(stats: SleepStats, f: UiFormatters) {
    val none = stringResource(R.string.sleep_stats_none_value)
    val tiles = listOf(
        Triple(stringResource(R.string.sleep_stats_avg_sleep), stats.averageSleepMinutes?.let { f.duration.duration(it * MINUTE) } ?: none, null),
        Triple(
            stringResource(R.string.sleep_stats_goal_met),
            if (stats.nightsWithData > 0) stringResource(R.string.sleep_stats_goal_met_value, f.time.number(stats.nightsMeetingGoal), f.time.number(stats.nightsWithData)) else none,
            f.duration.duration(stats.goalMinutes * MINUTE),
        ),
        Triple(
            stringResource(R.string.sleep_stats_wake_typical),
            stats.averageWakeMinute?.let { f.time.time(it / 60, it % 60) } ?: none,
            stats.wakeSpreadMinutes?.let { stringResource(R.string.sleep_stats_wake_spread, f.duration.duration(it * MINUTE)) },
        ),
    )
    val spacing = AppTheme.spacing
    if (isLargeFont()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.gutter)) {
            tiles.forEach { (label, value, supporting) -> StatTile(label, value, supporting, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            tiles.forEach { (label, value, supporting) -> StatTile(label, value, supporting, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, supporting: String?, modifier: Modifier) {
    val tokens = AppTheme.tokens
    AppCard(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = tokens.typography.labelMedium.thaiSafe(label), color = AppTheme.colors.onSurfaceVariant)
        Spacer(Modifier.height(tokens.spacing.xs))
        // One line, shrinking when a tile is narrow (three in a row, Thai durations).
        val style = tokens.typography.titleMedium.thaiSafe(value)
        Text(
            text = value,
            style = style,
            color = LocalContentColor.current,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = if (style.fontSize.isSpecified) style.fontSize else 16.sp, stepSize = 0.5.sp),
        )
        if (supporting != null) {
            Text(supporting, style = tokens.typography.bodySmall.thaiSafe(supporting), color = AppTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun DurationCard(stats: SleepStats, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val colors = rememberSleepChartColors()
    val values = stats.days.map { it.sleepMinutes?.toFloat() }
    val maxHours = max(ceil(max(stats.goalMinutes, stats.days.maxOfOrNull { it.sleepMinutes ?: 0 } ?: 0) / 60f / 2f).toInt() * 2, 4)
    val ticks = (0..maxHours step if (maxHours > 8) 4 else 2).map { h -> AxisTick(h * 60f, if (h == 0) f.time.number(0) else f.duration.duration(h * HOUR)) }
    val noData = stringResource(R.string.sleep_stats_no_data)
    val description = stringResource(
        R.string.sleep_stats_chart_duration_cd,
        dayList(stats, f) { day -> day.sleepMinutes?.let { f.duration.duration(it * MINUTE) } ?: noData },
    )
    AppCard(Modifier.fillMaxWidth()) {
        CardTitle(stringResource(R.string.sleep_stats_duration_title))
        Spacer(Modifier.height(tokens.spacing.md))
        DayBarChart(
            values = values,
            xLabels = xLabels(stats, f),
            ticks = ticks,
            maxValue = maxHours * 60f,
            colors = colors,
            description = description,
            estimated = stats.days.map { it.source == NightSource.ESTIMATED },
            goal = stats.goalMinutes.toFloat(),
        )
        Spacer(Modifier.height(tokens.spacing.sm))
        Legend {
            if (stats.hasHealthData || !stats.hasEstimates) LegendItem(colors.bar, stringResource(R.string.sleep_stats_legend_health))
            if (stats.hasEstimates) LegendItem(colors.estimated, stringResource(R.string.sleep_stats_legend_estimated))
            LegendItem(colors.goal, stringResource(R.string.sleep_stats_legend_goal, f.duration.duration(stats.goalMinutes * MINUTE)))
        }
    }
}

@Composable
private fun WakeCard(stats: SleepStats, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val colors = rememberSleepChartColors()
    val noData = stringResource(R.string.sleep_stats_no_data)
    val description = stringResource(
        R.string.sleep_stats_chart_wake_cd,
        dayList(stats, f) { day -> day.wakeMinute?.let { f.time.time(it / 60, it % 60) } ?: noData },
    )
    AppCard(Modifier.fillMaxWidth()) {
        val spread = stats.wakeSpreadMinutes
        CardTitle(stringResource(R.string.sleep_stats_wake_title)) {
            if (spread != null) {
                val label = stringResource(
                    when (SleepStatsCalculator.regularity(spread)) {
                        WakeRegularity.REGULAR -> R.string.sleep_stats_wake_regular
                        WakeRegularity.FAIR -> R.string.sleep_stats_wake_fair
                        WakeRegularity.IRREGULAR -> R.string.sleep_stats_wake_irregular
                    },
                )
                Text(label, style = tokens.typography.labelMedium.thaiSafe(label), color = AppTheme.colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(tokens.spacing.md))
        WakeTimeChart(
            minutes = stats.days.map { it.wakeMinute },
            average = stats.averageWakeMinute,
            spread = spread,
            xLabels = xLabels(stats, f),
            hourLabel = { hour -> f.time.time(hour % 24, 0) },
            colors = colors,
            description = description,
        )
        val average = stats.averageWakeMinute
        if (average != null) {
            Spacer(Modifier.height(tokens.spacing.sm))
            Legend { LegendItem(colors.goal, stringResource(R.string.sleep_stats_wake_legend_average)) }
        }
        if (average != null && spread != null) {
            Spacer(Modifier.height(tokens.spacing.sm))
            val caption = stringResource(R.string.sleep_stats_wake_caption, f.time.time(average / 60, average % 60), f.duration.duration(spread * MINUTE))
            Text(caption, style = tokens.typography.bodyMedium.thaiSafe(caption), color = LocalContentColor.current)
        }
    }
}

@Composable
private fun SnoozeCard(stats: SleepStats, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val colors = rememberSleepChartColors()
    val maxSnoozes = max(3, stats.days.maxOfOrNull { it.snoozes } ?: 0)
    val step = if (maxSnoozes > 6) ceil(maxSnoozes / 3f).toInt() else 1
    val top = ceil(maxSnoozes / step.toFloat()).toInt() * step
    val ticks = (0..top step step).map { AxisTick(it.toFloat(), f.time.number(it)) }
    val description = stringResource(R.string.sleep_stats_chart_snooze_cd, dayList(stats, f) { day -> f.time.number(day.snoozes) })
    AppCard(Modifier.fillMaxWidth()) {
        CardTitle(stringResource(R.string.sleep_stats_snoozes_title)) {
            val total = f.time.localize(pluralStringResource(R.plurals.sleep_stats_snoozes_total, stats.totalSnoozes, stats.totalSnoozes))
            Text(total, style = tokens.typography.labelMedium.thaiSafe(total), color = AppTheme.colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(tokens.spacing.md))
        DayBarChart(
            values = stats.days.map { it.snoozes.toFloat() },
            xLabels = xLabels(stats, f),
            ticks = ticks,
            maxValue = top.toFloat(),
            colors = colors,
            description = description,
            height = SMALL_CHART_HEIGHT,
        )
        Spacer(Modifier.height(tokens.spacing.sm))
        val average = stats.averageSnoozes
        val caption = when {
            stats.totalSnoozes == 0 -> stringResource(R.string.sleep_stats_snoozes_none)
            average != null -> stringResource(R.string.sleep_stats_snoozes_per_day, f.time.localize(String.format(Locale.ROOT, "%.1f", average)))
            else -> null
        }
        if (caption != null) Text(caption, style = tokens.typography.bodyMedium.thaiSafe(caption), color = LocalContentColor.current)
    }
}

@Composable
private fun MissionCard(stats: SleepStats, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val colors = rememberSleepChartColors()
    val average = stats.averageMissionMillis
    AppCard(Modifier.fillMaxWidth()) {
        CardTitle(stringResource(R.string.sleep_stats_missions_title))
        Spacer(Modifier.height(tokens.spacing.sm))
        if (average == null) {
            val none = stringResource(R.string.sleep_stats_missions_none)
            Text(none, style = tokens.typography.bodyMedium.thaiSafe(none), color = AppTheme.colors.onSurfaceVariant)
            return@AppCard
        }
        val text = stringResource(R.string.sleep_stats_missions_avg, f.duration.durationWithSeconds(average))
        Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = LocalContentColor.current)
        Spacer(Modifier.height(tokens.spacing.md))
        val seconds = stats.days.map { day -> day.missionMillis?.let { it / 1_000f } }
        val maxSeconds = max(60f, seconds.maxOfOrNull { it ?: 0f } ?: 0f)
        val stepSeconds = when {
            maxSeconds <= 60f -> 30
            maxSeconds <= 180f -> 60
            else -> 120
        }
        val top = ceil(maxSeconds / stepSeconds).toInt() * stepSeconds
        val noData = stringResource(R.string.sleep_stats_no_data)
        DayBarChart(
            values = seconds,
            xLabels = xLabels(stats, f),
            ticks = (0..top step stepSeconds).map { AxisTick(it.toFloat(), if (it == 0) f.time.number(0) else f.duration.durationWithSeconds(it * 1_000L)) },
            maxValue = top.toFloat(),
            colors = colors,
            description = stringResource(
                R.string.sleep_stats_chart_mission_cd,
                dayList(stats, f) { day -> day.missionMillis?.let { f.duration.durationWithSeconds(it) } ?: noData },
            ),
            height = SMALL_CHART_HEIGHT,
        )
    }
}

@Composable
private fun Legend(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
    ) { content() }
}

@Composable
private fun LegendItem(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LegendDot(color)
        Spacer(Modifier.width(AppTheme.spacing.xs))
        Text(text, style = AppTheme.typography.labelMedium.thaiSafe(text), color = AppTheme.colors.onSurfaceVariant)
    }
}

/** Day labels under the charts: short weekday names for a week, every 5th day number for a month. */
@Composable
private fun xLabels(stats: SleepStats, f: UiFormatters): List<String?> = when (stats.period) {
    StatsPeriod.WEEK -> stats.days.map { f.days.narrow(it.date.dayOfWeek.value) }
    StatsPeriod.MONTH -> stats.days.mapIndexed { index, day ->
        if ((stats.days.size - 1 - index) % 5 == 0) f.time.number(day.date.dayOfMonth) else null
    }
}

/** "Mon 7 h 5 min, Tue no data, …" for TalkBack. */
@Composable
private fun dayList(stats: SleepStats, f: UiFormatters, value: (DayStat) -> String): String {
    val separator = stringResource(R.string.sleep_stats_list_separator)
    val entry = stringResource(R.string.sleep_stats_day_value)
    return stats.days.joinToString(separator) { day -> String.format(entry, dayName(day.date, f), value(day)) }
}

private fun dayName(date: LocalDate, f: UiFormatters): String = f.time.dayMonth(date)

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private val SMALL_CHART_HEIGHT = 132.dp
