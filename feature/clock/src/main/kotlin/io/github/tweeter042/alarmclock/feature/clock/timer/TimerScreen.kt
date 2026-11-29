package io.github.tweeter042.alarmclock.feature.clock.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFab
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.permission.NotificationPermissionCard
import io.github.tweeter042.alarmclock.core.ui.picker.DurationDigits
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.clock.R

/**
 * The Timer tab. Without timers it is the new-timer composer (keypad, presets, Start in the lower
 * half); with timers it lists them (one big ring for a single timer, compact rows for several),
 * the Galaxy Watch's own timers under "On watch" (their buttons, [watchActions], ask the watch),
 * the presets for a quick extra timer, and a FAB for a new one.
 */
@Composable
internal fun TimerScreen(
    state: TimerUiState,
    actions: TimerActions,
    digits: DurationDigits,
    onDigitsChange: (DurationDigits) -> Unit,
    snackbarHostState: SnackbarHostState,
    topActions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    watchActions: TimerActions = TimerActions(),
) {
    val formatters = rememberUiFormatters()
    val subtitle = if (state.runningCount > 0) {
        formatters.time.localize(pluralStringResource(R.plurals.clock_timer_running_count, state.runningCount, state.runningCount))
    } else {
        null
    }
    val composing = state.loaded && !state.hasTimers && !state.hasWatchTimers
    AppScaffold(
        title = stringResource(R.string.clock_timer_title),
        subtitle = subtitle,
        modifier = modifier.testTag(ClockTestTags.TIMER),
        actions = topActions,
        bottomBar = {
            if (composing) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(AppTheme.colors.bar)
                        .padding(horizontal = AppTheme.spacing.screen, vertical = AppTheme.spacing.md),
                ) {
                    StartTimerButton(digits, actions.onStartNew)
                }
            }
        },
        floatingActionButton = {
            if (state.loaded && !composing) {
                AppFab(icon = AppIcons.Add, contentDescription = stringResource(R.string.clock_timer_add), onClick = actions.onAddTimer)
            }
        },
        snackbarHostState = snackbarHostState,
    ) { padding ->
        when {
            !state.loaded -> Box(Modifier.fillMaxSize().padding(padding)) { LoadingState() }
            composing -> Composer(state, actions, digits, onDigitsChange, padding)
            else -> TimerList(state, actions, watchActions, padding)
        }
    }
}

@Composable
private fun Composer(
    state: TimerUiState,
    actions: TimerActions,
    digits: DurationDigits,
    onDigitsChange: (DurationDigits) -> Unit,
    padding: PaddingValues,
) {
    val spacing = AppTheme.spacing
    LazyColumn(
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.gutter),
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = padding.calculateBottomPadding())
            .testTag(ClockTestTags.TIMER_LIST),
    ) {
        item(key = "notifications", contentType = "notifications") {
            NotificationPermissionCard(Modifier.padding(horizontal = spacing.screen))
        }
        item(key = "composer", contentType = "composer") {
            TimerComposer(
                digits = digits,
                onDigitsChange = onDigitsChange,
                presets = state.presets,
                onStartPreset = actions.onStartPreset,
                onEditPreset = actions.onEditPreset,
                onAddPreset = actions.onAddPreset,
            )
        }
    }
}

@Composable
private fun TimerList(state: TimerUiState, actions: TimerActions, watchActions: TimerActions, padding: PaddingValues) {
    val spacing = AppTheme.spacing
    val single = state.timers.size == 1
    LazyColumn(
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + FAB_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(spacing.gutter),
        modifier = Modifier.fillMaxSize().testTag(ClockTestTags.TIMER_LIST),
    ) {
        item(key = "notifications", contentType = "notifications") {
            NotificationPermissionCard(Modifier.padding(horizontal = spacing.screen))
        }
        items(state.timers, key = { it.id }, contentType = { "timer" }) { timer ->
            TimerCard(
                timer = timer,
                large = single,
                actions = actions,
                modifier = Modifier.animateItem().padding(horizontal = spacing.screen),
            )
        }
        if (state.hasWatchTimers) {
            item(key = "watch-header", contentType = "header") {
                WatchTimersHeader(state.watch.connected, Modifier.animateItem())
            }
            // Watch ids are their own range: keyed apart from the phone's timers.
            items(state.watch.timers, key = { "watch-${it.id}" }, contentType = { "timer" }) { timer ->
                TimerCard(
                    timer = timer,
                    large = false,
                    actions = watchActions,
                    modifier = Modifier.animateItem().padding(horizontal = spacing.screen),
                    source = TimerSource.Watch(connected = state.watch.connected),
                )
            }
        }
        item(key = "presets", contentType = "presets") {
            PresetsRow(state.presets, actions.onStartPreset, actions.onEditPreset, actions.onAddPreset, Modifier.animateItem())
        }
    }
}

/** "On watch", with "Not connected" while the watch is out of reach. */
@Composable
private fun WatchTimersHeader(connected: Boolean, modifier: Modifier = Modifier) {
    SectionHeader(
        text = stringResource(R.string.clock_timer_on_watch),
        // Like "Presets" below it.
        modifier = modifier.padding(horizontal = AppTheme.spacing.screen).testTag(ClockTestTags.WATCH_TIMERS),
        action = if (connected) {
            null
        } else {
            {
                Text(
                    text = stringResource(R.string.clock_timer_watch_not_connected),
                    style = AppTheme.typography.labelMedium,
                    color = AppTheme.colors.onSurfaceVariant,
                )
            }
        },
    )
}

private val FAB_CLEARANCE = 88.dp
