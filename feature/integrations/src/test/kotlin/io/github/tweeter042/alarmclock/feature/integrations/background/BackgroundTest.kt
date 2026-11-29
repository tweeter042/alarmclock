package io.github.tweeter042.alarmclock.feature.integrations.background

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmEvent
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmKind
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.MorningSettings
import io.github.tweeter042.alarmclock.core.model.settings.WeatherSettings
import io.github.tweeter042.alarmclock.feature.integrations.IntegrationHooks
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CachedEvents
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarEventCache
import io.github.tweeter042.alarmclock.feature.integrations.common.JsonFileStore
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeCalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeClock
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeNews
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeWeatherProvider
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class IntegrationsWorkTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setMinimumLoggingLevel(Log.WARN).setExecutor(SynchronousExecutor()).build(),
        )
    }

    private fun state(name: String): WorkInfo.State? =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().firstOrNull()?.state

    @Test
    fun `weather refresh runs periodically only while weather is on`() {
        IntegrationsWork.scheduleWeather(context, enabled = true)
        assertEquals(WorkInfo.State.ENQUEUED, state(IntegrationsWork.WEATHER_WORK))
        val info = WorkManager.getInstance(context).getWorkInfosForUniqueWork(IntegrationsWork.WEATHER_WORK).get().single()
        assertEquals(3 * 60 * 60 * 1000L, info.periodicityInfo?.repeatIntervalMillis)
        assertEquals(androidx.work.NetworkType.CONNECTED, info.constraints.requiredNetworkType)
        IntegrationsWork.scheduleWeather(context, enabled = false)
        assertEquals(WorkInfo.State.CANCELLED, state(IntegrationsWork.WEATHER_WORK))
    }

    @Test
    fun `geofence repair runs while a location alarm is on`() {
        IntegrationsWork.scheduleGeofenceRepair(context, enabled = true)
        assertEquals(WorkInfo.State.ENQUEUED, state(IntegrationsWork.GEOFENCE_WORK))
        IntegrationsWork.scheduleGeofenceRepair(context, enabled = false)
        assertEquals(WorkInfo.State.CANCELLED, state(IntegrationsWork.GEOFENCE_WORK))
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class IntegrationHooksTest {
    private val folder = java.nio.file.Files.createTempDirectory("integ-test").toFile().apply { deleteOnExit() }

    private val clock = FakeClock()
    private val settings = FakeSettingsRepository(AppSettings(morning = MorningSettings(newsFeedUrl = "https://news.example.com/rss")))
    private val weather = FakeWeatherProvider()
    private val meeting = CalendarEvent(1, 1, "Standup", TestTime.at(2026, 11, 30, 9), TestTime.at(2026, 11, 30, 9, 15), false)
    private val calendar = FakeCalendarSource(eventList = listOf(meeting))
    private val news = FakeNews()
    private val cache = CalendarEventCache(JsonFileStore(folder.resolve("events.json"), CachedEvents.serializer()))
    private val hooks = IntegrationHooks(settings, weather, calendar, cache, news, clock)
    private val occurrence = TestTime.at(2026, 11, 30, 7)

    private fun event(kind: PreAlarmKind) = PreAlarmEvent(kind, alarmId = 1, occurrenceAt = occurrence, triggerAt = occurrence - 30 * 60_000)

    @Test
    fun `prefetch refreshes weather, calendar and news`() = runBlocking {
        hooks.onPreAlarm(event(PreAlarmKind.PREFETCH), Alarm())
        assertEquals(1, weather.refreshCalls)
        assertEquals(1, news.calls)
        val cached = cache.eventsBetween(TestTime.at(2026, 11, 30, 0), TestTime.at(2026, 12, 1, 0), clock.now)
        assertNotNull(cached)
        assertEquals(listOf(meeting), cached)
    }

    @Test
    fun `other pre-alarm events and switched-off sources do nothing`() = runBlocking {
        hooks.onPreAlarm(event(PreAlarmKind.UPCOMING_NOTICE), Alarm())
        assertEquals(0, weather.refreshCalls)
        assertEquals(0, calendar.eventQueries)

        settings.state.value = AppSettings(weather = WeatherSettings(enabled = false))
        calendar.permission = false
        hooks.onPreAlarm(event(PreAlarmKind.PREFETCH), Alarm())
        assertEquals(0, weather.refreshCalls)
        assertEquals(0, news.calls)
        assertNull(cache.eventsBetween(occurrence, occurrence + 1, clock.now))
    }

    @Test
    fun `a calendar that cannot be read is not cached as empty`() = runBlocking {
        calendar.readable = false
        hooks.onPreAlarm(event(PreAlarmKind.PREFETCH), Alarm())
        assertNull(cache.eventsBetween(TestTime.at(2026, 11, 30, 0), TestTime.at(2026, 12, 1, 0), clock.now))
    }

    @Test
    fun `a failed read keeps the last good copy`() = runBlocking {
        hooks.onPreAlarm(event(PreAlarmKind.PREFETCH), Alarm())
        calendar.readable = false
        clock.advanceMinutes(30)
        hooks.onPreAlarm(event(PreAlarmKind.PREFETCH), Alarm())
        assertEquals(listOf(meeting), cache.eventsBetween(TestTime.at(2026, 11, 30, 0), TestTime.at(2026, 12, 1, 0), clock.now))
    }

    @Test
    fun `a stale cache is not trusted`() = runBlocking {
        hooks.onPreAlarm(event(PreAlarmKind.PREFETCH), Alarm())
        assertTrue(cache.eventsBetween(occurrence, occurrence + 1, clock.now + 25L * 60 * 60 * 1000) == null)
    }
}
