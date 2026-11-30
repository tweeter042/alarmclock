package io.github.tweeter042.alarmclock.feature.integrations

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngineHooks
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.feature.integrations.background.IntegrationsWork
import io.github.tweeter042.alarmclock.feature.integrations.briefing.DefaultBriefingComposer
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CachedEvents
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarChoiceKeeper
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarChoices
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarEventCache
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarUnreadableException
import io.github.tweeter042.alarmclock.feature.integrations.calendar.ContentCalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.calendar.StrictCalendarSource
import io.github.tweeter042.alarmclock.feature.integrations.calendar.calendarChoice
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationStorage
import io.github.tweeter042.alarmclock.feature.integrations.common.JsonFileStore
import io.github.tweeter042.alarmclock.feature.integrations.common.OkHttpFetcher
import io.github.tweeter042.alarmclock.feature.integrations.common.orNull
import io.github.tweeter042.alarmclock.feature.integrations.holiday.DefaultHolidayProvider
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayMerge
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ResourceHolidayNames
import io.github.tweeter042.alarmclock.feature.integrations.holiday.ThaiHolidayGenerator
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceRegistrar
import io.github.tweeter042.alarmclock.feature.integrations.location.LocationAlarmRules
import io.github.tweeter042.alarmclock.feature.integrations.news.CachedFeed
import io.github.tweeter042.alarmclock.feature.integrations.news.FeedNewsProvider
import io.github.tweeter042.alarmclock.feature.integrations.quote.ResourceQuoteProvider
import io.github.tweeter042.alarmclock.feature.integrations.speech.TtsSpeaker
import io.github.tweeter042.alarmclock.feature.integrations.weather.AndroidDeviceLocator
import io.github.tweeter042.alarmclock.feature.integrations.weather.GeocoderPlaceNamer
import io.github.tweeter042.alarmclock.feature.integrations.weather.OpenMeteoWeatherProvider
import io.github.tweeter042.alarmclock.feature.integrations.weather.WeatherCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The integrations, built once by the app (manual DI). Every member is typed as its core:model
 * interface; wire them into the `AppGraph` (`weather`, `holidayProvider`, `calendar`, `speaker`,
 * `briefing`, `quotes`, `news`), into the engine's `EngineDependencies` (speaker, briefing,
 * weather, holidays, calendar) and add [hooks] to the engine hooks. Call [start] from
 * `Application.onCreate`.
 *
 * Construction does no I/O and is safe in Direct Boot; members are created on first use. All
 * caches live in device-protected storage.
 */
class IntegrationServices(
    context: Context,
    private val settings: SettingsRepository,
    private val holidays: HolidayRepository,
    private val locationAlarms: LocationAlarmRepository,
    private val appScope: CoroutineScope,
    /** The calendar alarm rules, whose restored calendars are found again on this phone ([calendarChoices]). */
    private val calendarRules: CalendarRuleRepository? = null,
    /**
     * False while data Android's backup restored waits to be handled (:app): its calendar ids may
     * be another phone's, so no identities are recorded for them yet.
     */
    private val calendarIdsAreThisPhones: () -> Boolean = { true },
) {
    private val app: Context = context.applicationContext ?: context
    private val log = IntegLog.integrations
    private val clock: IntegrationClock = IntegrationClock.System
    private val started = AtomicBoolean(false)
    private val unlockedStarted = AtomicBoolean(false)

    private val http by lazy { OkHttpFetcher(userAgent = "${app.packageName} (Android)") }
    private val calendarSource by lazy { ContentCalendarSource(app) }
    private val calendarCache by lazy { CalendarEventCache(JsonFileStore(IntegrationStorage.file(app, "calendar_events.json"), CachedEvents.serializer())) }
    private val holidayProviderImpl by lazy {
        DefaultHolidayProvider(settings, holidays, calendarSource, ThaiHolidayGenerator(ResourceHolidayNames(app)), clock) {
            calendarChoices.updateHolidays()
        }
    }

    /**
     * Keeps calendar choices (calendar alarm rules, holiday calendars) on this phone's calendars:
     * restored ones are found again by their identities (at start, after a restore while the app
     * runs, and when the calendar screens refresh); identities are recorded for choices saved
     * before they were kept.
     */
    val calendarChoices: CalendarChoiceKeeper by lazy { CalendarChoiceKeeper(settings, calendarRules, calendarSource) }

    /** Open-Meteo weather with a device-protected cache. */
    val weather: WeatherProvider by lazy {
        OpenMeteoWeatherProvider(
            settings = settings,
            store = JsonFileStore(IntegrationStorage.file(app, "weather.json"), WeatherCache.serializer()),
            http = http,
            locator = AndroidDeviceLocator(app),
            namer = GeocoderPlaceNamer(app),
            clock = clock,
        )
    }

    /** Built-in Thai holidays + custom + calendar imports. */
    val holidayProvider: HolidayProvider get() = holidayProviderImpl

    /** The device calendars (CalendarContract). */
    val calendar: CalendarSource get() = calendarSource

    /**
     * The device calendars for the alarm engine (`EngineDependencies.calendar`): like [calendar],
     * but `events()` throws [CalendarUnreadableException] when the calendar cannot be read (the
     * provider is unavailable before the first unlock, or failing) instead of answering "no
     * events", so the engine keeps the calendar alarms it planned before rather than dropping them.
     */
    val engineCalendar: CalendarSource by lazy { StrictCalendarSource(calendarSource, calendarSource) }

    /** Text-to-speech (alarm stream, Thai / English). */
    val speaker: Speaker by lazy { TtsSpeaker(app, appScope) }

    val quotes: QuoteProvider by lazy { ResourceQuoteProvider(app) }

    /** RSS / Atom headlines of `settings.morning.newsFeedUrl`. */
    val news: NewsProvider by lazy {
        FeedNewsProvider(settings, http, JsonFileStore(IntegrationStorage.file(app, "news.json"), CachedFeed.serializer()), clock)
    }

    /** The spoken morning briefing. */
    val briefing: BriefingComposer by lazy {
        DefaultBriefingComposer(app, settings, weather, calendarSource, calendarCache, quotes, news, clock)
    }

    /** Add to the engine's hooks: refreshes weather, calendar and news caches before alarms. */
    val hooks: AlarmEngineHooks by lazy { IntegrationHooks(settings, weather, calendarSource, calendarCache, news, clock) }

    private val geofences by lazy { GeofenceRegistrar.create(app, locationAlarms) }

    /**
     * Background registration; returns immediately and is safe to call in Direct Boot (where it
     * waits for the first unlock): keeps the geofences in step with the location alarms (also
     * after boot and app updates, see the manifest), schedules the periodic weather refresh while
     * weather is on, and re-imports holiday calendars once a week.
     */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        if (IntegrationsWork.isUserUnlocked(app)) {
            startUnlocked("app start")
        } else {
            waitForUnlock()
        }
    }

    private fun startUnlocked(reason: String) {
        if (!unlockedStarted.compareAndSet(false, true)) return
        log.i("Starting integrations ($reason)")
        appScope.launch {
            settings.settings.map { it.weather.enabled }.distinctUntilChanged().collect { enabled ->
                IntegrationsWork.scheduleWeather(app, enabled)
            }
        }
        appScope.launch {
            var why = reason
            locationAlarms.observe()
                .map { list -> LocationAlarmRules.specs(list) }
                .distinctUntilChanged()
                .debounce(SYNC_DEBOUNCE_MILLIS)
                .collect { specs ->
                    orNull(log, "Geofence sync") { geofences.sync(why) }
                    why = "location alarms changed"
                    IntegrationsWork.scheduleGeofenceRepair(app, specs.isNotEmpty())
                }
        }
        appScope.launch {
            // Restored calendar choices are found again first: the holiday import waits for them
            // (it would read another phone's calendars, or none, and replace the restored holidays).
            orNull(log, "Calendar choices") { calendarChoices.update(backfill = calendarIdsAreThisPhones()) }
            orNull(log, "Holiday import") {
                val prefs = settings.current().holidays
                if (prefs.calendarState == CalendarChoiceState.OK &&
                    HolidayMerge.importDue(prefs.lastCalendarImportAt, prefs.calendarIds, clock.now()) &&
                    calendarSource.hasPermission()
                ) {
                    holidayProviderImpl.importFromCalendars()
                }
            }
            // A backup restored while the app runs: its calendar choices are found again at once.
            restoredCalendarChoices().drop(1).collect { restored ->
                if (restored) orNull(log, "Calendar choices") { calendarChoices.update() }
            }
        }
    }

    /**
     * Finds restored calendar choices again now if one waits (restored, or to be chosen again and
     * still worth a try) and the calendar can be read: for the app coming to the foreground, as
     * calendar access may have been allowed in the system settings meanwhile. Returns at once.
     */
    fun findRestoredCalendars() {
        if (!unlockedStarted.get()) return
        appScope.launch {
            orNull(log, "Calendar choices") {
                if (calendarSource.hasPermission() && calendarChoicesWaiting()) calendarChoices.update()
            }
        }
    }

    private suspend fun calendarChoicesWaiting(): Boolean =
        CalendarChoices.waiting(settings.current().holidays.calendarChoice) ||
            calendarRules?.getAll().orEmpty().any { CalendarChoices.waiting(it.calendarChoice) }

    /** Whether a calendar choice waits to be found again on this phone (CalendarChoiceState.RESTORED). */
    private fun restoredCalendarChoices(): Flow<Boolean> {
        val holidaysRestored = settings.settings.map { it.holidays.calendarState == CalendarChoiceState.RESTORED }
        val rulesRestored = calendarRules?.observe()?.map { rules -> rules.any { it.calendarState == CalendarChoiceState.RESTORED } } ?: flowOf(false)
        return combine(holidaysRestored, rulesRestored) { holidays, rules -> holidays || rules }
            .catch { emit(false) }
            .distinctUntilChanged()
    }

    private fun waitForUnlock() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_USER_UNLOCKED) return
                runCatching { app.unregisterReceiver(this) }
                startUnlocked("first unlock")
            }
        }
        try {
            ContextCompat.registerReceiver(app, receiver, IntentFilter(Intent.ACTION_USER_UNLOCKED), ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (e: RuntimeException) {
            log.w("Could not wait for the first unlock", e)
        }
        // The phone may have been unlocked between the check and the registration.
        if (IntegrationsWork.isUserUnlocked(app)) {
            runCatching { app.unregisterReceiver(receiver) }
            startUnlocked("app start")
        }
    }

    private companion object {
        const val SYNC_DEBOUNCE_MILLIS = 500L
    }
}
