package io.github.tweeter042.alarmclock.feature.ringing.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCheckbox
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.util.rememberAppHaptics
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.core.ui.time.rememberRemainingMillis
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.ringing.R
import io.github.tweeter042.alarmclock.feature.ringing.logic.BriefingUi
import io.github.tweeter042.alarmclock.feature.ringing.logic.Greeting
import io.github.tweeter042.alarmclock.feature.ringing.logic.RingUiState
import io.github.tweeter042.alarmclock.feature.ringing.logic.RoutineUi
import io.github.tweeter042.alarmclock.feature.ringing.logic.WeatherUi
import java.time.Instant
import java.time.ZoneId

/** How long the morning screen waits before opening the alarm's app (any touch cancels). */
internal const val AUTO_OPEN_MILLIS = 10_000L

/** Most calendar events / headlines on the card. */
private const val MAX_EVENTS = 5
private const val MAX_HEADLINES = 4

/**
 * The morning screen after dismissing: a greeting, the briefing (weather, today's events, a quote,
 * headlines; cached data first), the morning-routine checklist and the alarm's app, which opens
 * by itself after [AUTO_OPEN_MILLIS] unless the user touches the screen.
 */
@Composable
internal fun AfterDismissContent(
    state: RingUiState.AfterDismiss,
    actions: RingActions,
    deviceLocked: Boolean,
    modifier: Modifier = Modifier,
) {
    val f = rememberUiFormatters()
    val zone = rememberZone()
    val greeting = greetingText(state.greeting)
    val date = f.time.dateLong(Instant.ofEpochMilli(state.dismissedAt).atZone(zone).toLocalDate(), withYear = false)
    var autoOpenCancelled by rememberSaveable(state.header.ringId) { mutableStateOf(false) }
    val autoOpen = state.openApp?.takeIf { !autoOpenCancelled }
    val spacing = AppTheme.spacing

    Box(
        modifier
            .fillMaxSize()
            .semantics { paneTitle = greeting }
            .pointerInput(autoOpen != null) {
                if (autoOpen == null) return@pointerInput
                // Any touch means the user is reading: do not take them away.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    autoOpenCancelled = true
                }
            },
    ) {
        AppScaffold(
            title = greeting,
            subtitle = date,
            bottomBar = {
                MorningActions(
                    openApp = state.openApp,
                    autoOpen = autoOpen,
                    onCancelAutoOpen = { autoOpenCancelled = true },
                    actions = actions,
                )
            },
        ) { padding ->
            val direction = LocalLayoutDirection.current
            LazyColumn(
                contentPadding = PaddingValues(
                    start = padding.calculateStartPadding(direction) + spacing.screen,
                    end = padding.calculateEndPadding(direction) + spacing.screen,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + spacing.lg,
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier.fillMaxSize(),
            ) {
                state.awakeCheckAt?.let { at ->
                    item(key = "awake") { AwakeCheckNotice(f.time.time(at, zone)) }
                }
                state.briefing?.let { briefing -> briefingItems(briefing, deviceLocked, zone, actions) }
                state.routine?.let { routine ->
                    item(key = "routine-header") {
                        SectionHeader(
                            text = stringResource(R.string.ring_routine_title),
                            action = {
                                Text(
                                    text = stringResource(R.string.ring_routine_progress, f.time.number(routine.doneCount), f.time.number(routine.items.size)),
                                    style = AppTheme.typography.labelLarge,
                                    color = AppTheme.colors.onSurfaceVariant,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            },
                        )
                    }
                    item(key = "routine") { RoutineCard(routine, actions) }
                }
            }
        }
    }
}

@Composable
private fun greetingText(greeting: Greeting): String = stringResource(
    when (greeting) {
        Greeting.MORNING -> R.string.ring_greeting_morning
        Greeting.AFTERNOON -> R.string.ring_greeting_afternoon
        Greeting.EVENING -> R.string.ring_greeting_evening
        Greeting.NIGHT -> R.string.ring_greeting_night
    },
)

private fun androidx.compose.foundation.lazy.LazyListScope.briefingItems(
    briefing: BriefingUi,
    deviceLocked: Boolean,
    zone: ZoneId,
    actions: RingActions,
) {
    briefing.weather?.let { weather ->
        item(key = "weather-header") { SectionHeader(stringResource(R.string.ring_briefing_weather)) }
        item(key = "weather") { AppCard(Modifier.fillMaxWidth()) { WeatherDetail(weather) } }
    }
    briefing.events?.let { events ->
        item(key = "events-header") { SectionHeader(stringResource(R.string.ring_briefing_events)) }
        item(key = "events") {
            AppCard(Modifier.fillMaxWidth()) { EventList(events, briefing.calendarReadable, deviceLocked, zone, actions.unlock) }
        }
    }
    briefing.quote?.let { quote ->
        item(key = "quote-header") { SectionHeader(stringResource(R.string.ring_briefing_quote)) }
        item(key = "quote") { AppCard(Modifier.fillMaxWidth()) { QuoteBlock(quote) } }
    }
    if (briefing.headlines.isNotEmpty()) {
        item(key = "news-header") { SectionHeader(stringResource(R.string.ring_briefing_headlines)) }
        item(key = "news") { AppCard(Modifier.fillMaxWidth()) { HeadlineList(briefing.headlines) } }
    }
    when {
        briefing.loading -> item(key = "loading") { BriefingStatus(stringResource(R.string.ring_briefing_loading), loading = true) }
        briefing.isEmpty -> item(key = "unavailable") { BriefingStatus(stringResource(R.string.ring_briefing_unavailable), loading = false) }
    }
}

@Composable
private fun AwakeCheckNotice(time: String) {
    AppCard(Modifier.fillMaxWidth().padding(top = AppTheme.spacing.sm), variant = AppCardVariant.Emphasis) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
            Icon(AppIcons.Schedule, contentDescription = null, modifier = Modifier.size(24.dp))
            val text = stringResource(R.string.ring_awake_scheduled, time)
            Text(text, style = AppTheme.typography.bodyLarge.forScript(text))
        }
    }
}

@Composable
private fun WeatherDetail(weather: WeatherUi) {
    val snapshot = weather.snapshot
    val f = rememberUiFormatters()
    val degrees = temperature(snapshot.temperatureC, weather.unit)
    val condition = weatherName(snapshot.condition)
    val c = AppTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            weatherIcon(snapshot.condition, snapshot.isDay),
            contentDescription = null,
            tint = c.primary,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.width(AppTheme.spacing.lg))
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clearAndSetSemantics { contentDescription = "${degrees.spoken}, $condition" },
            ) {
                Text(degrees.shown, style = AppTheme.typography.headlineMedium, color = LocalContentColor.current)
                Spacer(Modifier.width(AppTheme.spacing.sm))
                Text(condition, style = AppTheme.typography.titleMedium.forScript(condition), color = LocalContentColor.current)
            }
            val high = snapshot.highC
            val low = snapshot.lowC
            if (high != null && low != null) {
                val highText = temperature(high, weather.unit)
                val lowText = temperature(low, weather.unit)
                val line = stringResource(R.string.ring_weather_high_low, highText.number, lowText.number)
                val lineSpoken = stringResource(R.string.ring_weather_high_low_cd, highText.spoken, lowText.spoken)
                Text(
                    line,
                    style = AppTheme.typography.bodyMedium.forScript(line),
                    color = c.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = lineSpoken },
                )
            }
            snapshot.precipitationChance?.takeIf { it > 0 }?.let { chance ->
                val text = stringResource(R.string.ring_weather_rain_chance, f.time.number(chance))
                Text(text, style = AppTheme.typography.bodyMedium.forScript(text), color = c.onSurfaceVariant)
            }
            snapshot.placeName?.takeIf { it.isNotBlank() }?.let { place ->
                Text(place, style = AppTheme.typography.bodySmall.forScript(place), color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Today's events. Empty: "Nothing on your calendar today", or "Calendar not available" when the
 * calendar could not be read ([calendarReadable] = false: then nothing is known about today).
 */
@Composable
private fun EventList(events: List<CalendarEvent>, calendarReadable: Boolean, deviceLocked: Boolean, zone: ZoneId, onUnlock: () -> Unit) {
    val f = rememberUiFormatters()
    val c = AppTheme.colors
    when {
        events.isEmpty() -> {
            val text = stringResource(if (calendarReadable) R.string.ring_briefing_no_events else R.string.ring_briefing_calendar_unavailable)
            Text(text, style = AppTheme.typography.bodyLarge.forScript(text), color = c.onSurfaceVariant)
        }
        deviceLocked -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Lock, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(AppTheme.spacing.md))
            val text = countString(R.plurals.ring_briefing_events_locked, events.size)
            Text(text, style = AppTheme.typography.bodyLarge.forScript(text), modifier = Modifier.weight(1f))
            AppButton(stringResource(R.string.ring_briefing_unlock), onUnlock, variant = AppButtonVariant.Text, size = AppButtonSize.Small)
        }
        else -> Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
            events.sortedWith(compareBy({ !it.allDay }, { it.begin })).take(MAX_EVENTS).forEach { event ->
                Row(Modifier.semantics(mergeDescendants = true) {}) {
                    val time = if (event.allDay) stringResource(R.string.ring_briefing_all_day) else f.time.time(event.begin, zone)
                    Text(
                        text = time,
                        style = AppTheme.typography.labelLarge.forScript(time),
                        color = c.primary,
                        modifier = Modifier.width(88.dp).padding(top = 2.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(event.title, style = AppTheme.typography.bodyLarge.forScript(event.title), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        event.location?.takeIf { it.isNotBlank() }?.let { location ->
                            Text(location, style = AppTheme.typography.bodySmall.forScript(location), color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuoteBlock(quote: Quote) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = quote.text,
            style = AppTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic).forScript(quote.text),
        )
        quote.author?.takeIf { it.isNotBlank() }?.let { author ->
            Spacer(Modifier.height(AppTheme.spacing.sm))
            val text = stringResource(R.string.ring_briefing_quote_author, author)
            Text(text, style = AppTheme.typography.bodyMedium.forScript(text), color = AppTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeadlineList(headlines: List<NewsHeadline>) {
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
        headlines.take(MAX_HEADLINES).forEach { headline ->
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                Text(headline.title, style = AppTheme.typography.bodyLarge.forScript(headline.title), maxLines = 3, overflow = TextOverflow.Ellipsis)
                headline.source?.takeIf { it.isNotBlank() }?.let { source ->
                    Text(source, style = AppTheme.typography.bodySmall.forScript(source), color = AppTheme.colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BriefingStatus(text: String, loading: Boolean) {
    AppCard(Modifier.fillMaxWidth().padding(top = AppTheme.spacing.sm), variant = AppCardVariant.Outlined) {
        Text(text, style = AppTheme.typography.bodyMedium.forScript(text), color = AppTheme.colors.onSurfaceVariant)
        if (loading) {
            Spacer(Modifier.height(AppTheme.spacing.sm))
            AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun RoutineCard(routine: RoutineUi, actions: RingActions) {
    val haptics = rememberAppHaptics()
    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = AppTheme.spacing.sm)) {
        routine.items.forEach { item ->
            AppListItem(
                headline = item.text,
                leading = { AppCheckbox(checked = item.done, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = item.done,
                    role = Role.Checkbox,
                    onValueChange = { done ->
                        haptics.toggle(done)
                        actions.toggleRoutineItem(item.id)
                    },
                ),
            )
        }
        AppButton(
            text = stringResource(R.string.ring_routine_all_done),
            onClick = {
                haptics.confirm()
                actions.close()
            },
            enabled = routine.allDone,
            variant = AppButtonVariant.Primary,
            leadingIcon = AppIcons.CheckCircle,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.card, vertical = AppTheme.spacing.sm),
        )
    }
}

/** The bottom actions: the alarm's app (with the auto-open countdown) and Close. */
@Composable
private fun MorningActions(
    openApp: OpenAppTarget?,
    autoOpen: OpenAppTarget?,
    onCancelAutoOpen: () -> Unit,
    actions: RingActions,
) {
    val c = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(Modifier.fillMaxWidth().background(c.bar)) {
        AppDivider()
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = spacing.screen, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            if (autoOpen != null) AutoOpenCountdown(autoOpen, onCancel = onCancelAutoOpen, onElapsed = { actions.openApp(autoOpen) })
            if (openApp != null) {
                AppButton(
                    text = stringResource(R.string.ring_open_app, openApp.label),
                    onClick = { actions.openApp(openApp) },
                    variant = AppButtonVariant.Primary,
                    size = AppButtonSize.Large,
                    leadingIcon = AppIcons.Music,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            AppButton(
                text = stringResource(R.string.ring_close),
                onClick = actions.close,
                variant = if (openApp != null) AppButtonVariant.Secondary else AppButtonVariant.Primary,
                size = AppButtonSize.Large,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** "Opening Spotify in 8 s" · Stay here. Follows LocalUiClock (frozen in previews and screenshots). */
@Composable
private fun AutoOpenCountdown(target: OpenAppTarget, onCancel: () -> Unit, onElapsed: () -> Unit) {
    val f = rememberUiFormatters()
    val clock = LocalUiClock.current
    val elapsed by rememberUpdatedState(onElapsed)
    val deadline = rememberSaveable(target.packageName) { clock.now() + AUTO_OPEN_MILLIS }
    val remaining = rememberRemainingMillis(deadline, onFinished = { elapsed() })
    Row(verticalAlignment = Alignment.CenterVertically) {
        val seconds = ((remaining + 999) / 1_000L) * 1_000L
        val text = stringResource(R.string.ring_open_app_countdown, target.label, f.duration.durationWithSeconds(seconds))
        val spoken = stringResource(R.string.ring_open_app_countdown, target.label, f.duration.durationWithSeconds(seconds, DurationStyle.LONG))
        Text(
            text = text,
            style = AppTheme.typography.bodyMedium.forScript(text),
            color = AppTheme.colors.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { contentDescription = spoken },
        )
        AppButton(stringResource(R.string.ring_open_app_stay), onCancel, variant = AppButtonVariant.Text, size = AppButtonSize.Small)
    }
}
