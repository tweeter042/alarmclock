package io.github.tweeter042.alarmclock.feature.clock.stopwatch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockSize
import io.github.tweeter042.alarmclock.core.designsystem.clock.ClockText
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.designsystem.theme.LocalThemeTokens
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.theme.ClockFace
import io.github.tweeter042.alarmclock.core.ui.LocalRegionSettings
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.ui.rememberTickingNow

/** Callbacks of [StopwatchScreen]. */
@Immutable
internal class StopwatchActions(
    val onToggle: () -> Unit = {},
    val onLap: () -> Unit = {},
    val onReset: () -> Unit = {},
)

/**
 * The Stopwatch tab: the elapsed time in the theme's clock face (updated every frame while it
 * runs), the running lap, the laps (fastest and slowest marked) and Lap/Reset + Start/Pause in a
 * bar at the bottom of the screen.
 */
@Composable
internal fun StopwatchScreen(
    state: StopwatchUiState,
    actions: StopwatchActions,
    topActions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScaffold(
        title = stringResource(R.string.clock_stopwatch_title),
        modifier = modifier.testTag(ClockTestTags.STOPWATCH),
        actions = topActions,
        bottomBar = { if (state.loaded) ControlsBar(state, actions) },
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.fillMaxSize().padding(padding)) { LoadingState() }
            return@AppScaffold
        }
        val spacing = AppTheme.spacing
        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = spacing.lg),
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
                .testTag(ClockTestTags.STOPWATCH_LIST),
        ) {
            item(key = "hero", contentType = "hero") { StopwatchHero(state.stopwatch) }
            if (state.laps.isNotEmpty()) {
                item(key = "header", contentType = "header") { LapHeader() }
                items(state.laps, key = { it.number }, contentType = { "lap" }) { lap ->
                    LapRow(lap, fastest = lap.number == state.stats.best, slowest = lap.number == state.stats.worst)
                }
            } else if (state.stopwatch.running) {
                item(key = "hint", contentType = "hint") {
                    Text(
                        text = stringResource(R.string.clock_stopwatch_no_laps),
                        style = AppTheme.typography.bodyMedium,
                        color = AppTheme.colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl, vertical = spacing.lg),
                    )
                }
            }
        }
    }
}

/** Elapsed time (and the running lap once there are laps), redrawn every frame while running. */
@Composable
private fun StopwatchHero(stopwatch: StopwatchState) {
    val spacing = AppTheme.spacing
    val formatters = rememberUiFormatters()
    val numerals = LocalRegionSettings.current.numerals
    val now = rememberTickingNow(active = stopwatch.running)
    val hundredths by remember(stopwatch) { derivedStateOf { StopwatchMath.elapsed(stopwatch, now.value) / 10L } }
    val seconds by remember(stopwatch) { derivedStateOf { StopwatchMath.elapsed(stopwatch, now.value) / 1_000L } }
    val reading = StopwatchMath.reading(hundredths * 10L)
    val tokens = AppTheme.tokens
    val flip = tokens.clockFace == ClockFace.FLIP
    // Split-flap cards cannot flip a hundred times a second: they show the hundredths on their own
    // small card and change without the flap animation while the stopwatch runs.
    val text = if (flip) "${reading.main}:${reading.hundredths}" else reading.text
    val spoken = stringResource(R.string.clock_stopwatch_elapsed_cd, formatters.duration.durationWithSeconds(seconds * 1_000L, DurationStyle.LONG))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.screen, vertical = spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
            if (flip && stopwatch.running) {
                CompositionLocalProvider(LocalThemeTokens provides tokens.copy(motion = tokens.motion.withReducedMotion(true))) {
                    ClockText(text, size = ClockSize.Hero, numerals = numerals)
                }
            } else {
                ClockText(text, size = ClockSize.Hero, numerals = numerals)
            }
        }
        if (stopwatch.laps.isNotEmpty()) {
            val lap by remember(stopwatch) { derivedStateOf { StopwatchMath.currentLap(stopwatch, now.value / 10L * 10L) } }
            Spacer(Modifier.height(spacing.sm))
            Text(
                text = stringResource(
                    R.string.clock_stopwatch_current_lap,
                    formatters.time.number(lap.number),
                    formatters.time.localize(StopwatchMath.format(lap.lapMs)),
                ),
                style = digitStyle(AppTheme.typography.titleMedium),
                color = AppTheme.colors.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
    }
}

/**
 * Very large text: each lap's time and total go on two lines instead of being cut off, and the
 * header stacks its two titles the same way. One rule for both, so they never disagree.
 */
@Composable
private fun lapsStacked(): Boolean = LocalDensity.current.fontScale > STACK_FONT_SCALE

@Composable
private fun LapHeader() {
    val spacing = AppTheme.spacing
    val style = AppTheme.typography.labelMedium
    val color = AppTheme.colors.onSurfaceVariant
    val lapTime = stringResource(R.string.clock_stopwatch_col_lap_time)
    val total = stringResource(R.string.clock_stopwatch_col_total)
    Column(Modifier.padding(horizontal = spacing.screen).testTag(ClockTestTags.LAP_HEADER)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.sm)) {
            Text(stringResource(R.string.clock_stopwatch_col_lap), style = style, color = color, modifier = Modifier.weight(LAP_WEIGHT))
            if (lapsStacked()) {
                // Lap time above total, as each row below shows them.
                Column(Modifier.weight(TIME_WEIGHT * 2), horizontalAlignment = Alignment.End) {
                    Text(lapTime, style = style, color = color, textAlign = TextAlign.End)
                    Text(total, style = style, color = color, textAlign = TextAlign.End)
                }
            } else {
                Text(lapTime, style = style, color = color, textAlign = TextAlign.End, modifier = Modifier.weight(TIME_WEIGHT))
                Text(total, style = style, color = color, textAlign = TextAlign.End, modifier = Modifier.weight(TIME_WEIGHT))
            }
        }
        AppDivider()
    }
}

@Composable
private fun LapRow(lap: Lap, fastest: Boolean, slowest: Boolean) {
    val spacing = AppTheme.spacing
    val c = AppTheme.colors
    val formatters = rememberUiFormatters()
    val accent = when {
        fastest -> ColorContrast.ensure(c.success, c.background)
        slowest -> ColorContrast.ensure(c.error, c.background)
        else -> Color.Unspecified
    }
    val lapTime = formatters.time.localize(StopwatchMath.format(lap.lapMs))
    val total = formatters.time.localize(StopwatchMath.format(lap.totalMs))
    val tag = when {
        fastest -> stringResource(R.string.clock_stopwatch_fastest)
        slowest -> stringResource(R.string.clock_stopwatch_slowest)
        else -> null
    }
    val spoken = listOfNotNull(stringResource(R.string.clock_stopwatch_lap_cd, formatters.time.number(lap.number), lapTime, total), tag).joinToString(", ")
    val stacked = lapsStacked()
    val digits = digitStyle(AppTheme.typography.bodyLarge)
    Column(Modifier.padding(horizontal = spacing.screen).clearAndSetSemantics { contentDescription = spoken }) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(LAP_WEIGHT)) {
                Text(formatters.time.localize(lap.number.toString().padStart(2, '0')), style = digits, color = if (accent.isSpecified()) accent else c.onBackground)
                if (tag != null) Text(tag, style = AppTheme.typography.labelSmall, color = accent, maxLines = 1)
            }
            if (stacked) {
                Column(Modifier.weight(TIME_WEIGHT * 2), horizontalAlignment = Alignment.End) {
                    Text(lapTime, style = digits.copy(fontWeight = FontWeight.Medium), color = if (accent.isSpecified()) accent else c.onBackground)
                    Text(total, style = digits, color = c.onSurfaceVariant)
                }
            } else {
                Text(
                    lapTime,
                    style = digits.copy(fontWeight = FontWeight.Medium),
                    color = if (accent.isSpecified()) accent else c.onBackground,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.weight(TIME_WEIGHT),
                )
                Text(total, style = digits, color = c.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(TIME_WEIGHT))
            }
        }
        AppDivider()
    }
}

/** Lap / Reset and Start / Pause / Resume, side by side in the lower part of the screen. */
@Composable
private fun ControlsBar(state: StopwatchUiState, actions: StopwatchActions) {
    val spacing = AppTheme.spacing
    val running = state.stopwatch.running
    Row(
        Modifier
            .fillMaxWidth()
            .background(AppTheme.colors.bar)
            .padding(horizontal = spacing.screen, vertical = spacing.md),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        if (running || state.isReset) {
            AppButton(
                text = stringResource(R.string.clock_action_lap),
                onClick = actions.onLap,
                enabled = running,
                variant = AppButtonVariant.Tonal,
                size = AppButtonSize.Large,
                leadingIcon = AppIcons.Flag,
                modifier = Modifier.weight(1f),
            )
        } else {
            AppButton(
                text = stringResource(R.string.clock_action_reset),
                onClick = actions.onReset,
                variant = AppButtonVariant.Secondary,
                size = AppButtonSize.Large,
                leadingIcon = AppIcons.Restart,
                modifier = Modifier.weight(1f),
            )
        }
        AppButton(
            text = stringResource(
                when {
                    running -> R.string.clock_action_pause
                    state.isReset -> R.string.clock_action_start
                    else -> R.string.clock_action_resume
                },
            ),
            onClick = actions.onToggle,
            size = AppButtonSize.Large,
            leadingIcon = if (running) AppIcons.Pause else AppIcons.Play,
            modifier = Modifier.weight(1f),
        )
    }
}

/** [base] in the theme's clock font with tabular figures, so columns of times line up. */
@Composable
private fun digitStyle(base: TextStyle): TextStyle = base.copy(fontFamily = AppTheme.typography.clockFamily, fontFeatureSettings = "tnum")

private fun Color.isSpecified(): Boolean = this != Color.Unspecified

private const val LAP_WEIGHT = 0.8f
private const val TIME_WEIGHT = 1.1f
private const val STACK_FONT_SCALE = 1.5f
