package io.github.tweeter042.alarmclock.feature.integrations

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmEvent
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmKind
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngineHooks
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarEventCache
import io.github.tweeter042.alarmclock.feature.integrations.calendar.eventsIfReadable
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import io.github.tweeter042.alarmclock.feature.integrations.common.orNull
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Engine hooks of the integrations. On [PreAlarmKind.PREFETCH] (shortly before an alarm) it
 * refreshes the weather, copies the next 36 hours of calendar events into the device-protected
 * [CalendarEventCache] and warms the news cache, so the ring screen and the briefing have fresh
 * data even if the phone is offline or locked when the alarm rings. Everything is bounded to
 * [BUDGET_MILLIS] (the engine allows 8 s) and never throws.
 */
class IntegrationHooks internal constructor(
    private val settings: SettingsRepository,
    private val weather: WeatherProvider,
    private val calendar: CalendarSource,
    private val calendarCache: CalendarEventCache,
    private val news: NewsProvider,
    private val clock: IntegrationClock = IntegrationClock.System,
) : AlarmEngineHooks {
    private val log = IntegLog.integrations

    override suspend fun onPreAlarm(event: PreAlarmEvent, alarm: Alarm) {
        if (event.kind != PreAlarmKind.PREFETCH) return
        withTimeoutOrNull(BUDGET_MILLIS) { prefetch(event) }
    }

    internal suspend fun prefetch(event: PreAlarmEvent) = coroutineScope {
        val prefs = orNull(log, "Reading settings") { settings.current() } ?: return@coroutineScope
        if (prefs.weather.enabled) {
            launch {
                // Shares the engine's own prefetch request (refreshes are single-flight).
                orNull(log, "Weather prefetch") { weather.refresh(force = false) }?.exceptionOrNull()?.let { log.w("Weather prefetch failed", it) }
            }
        }
        launch {
            orNull(log, "Calendar prefetch") {
                if (calendar.hasPermission()) {
                    val now = clock.now()
                    val from = minOf(now, event.occurrenceAt) - LOOKBACK_MILLIS
                    val to = maxOf(now, event.occurrenceAt) + CalendarEventCache.WINDOW_MILLIS
                    // A failed read is not "no events": keep the last good copy (it expires by itself).
                    val events = calendar.eventsIfReadable(from, to)
                    if (events != null) calendarCache.save(from, to, events, now) else log.w("Calendar prefetch: calendar not readable")
                }
            }
        }
        if (prefs.morning.newsFeedUrl.isNotBlank()) {
            launch { orNull(log, "News prefetch") { news.headlines() } }
        }
    }

    private companion object {
        const val BUDGET_MILLIS = 7_000L
        const val LOOKBACK_MILLIS = 12L * 60 * 60 * 1000
    }
}
