package io.github.tweeter042.alarmclock

import android.content.Context
import android.util.Log
import io.github.tweeter042.alarmclock.backup.RestoredData
import io.github.tweeter042.alarmclock.core.alarm.DefaultAlarmEngine
import io.github.tweeter042.alarmclock.core.alarm.EngineDependencies
import io.github.tweeter042.alarmclock.core.alarm.reliability.DefaultReliabilityChecker
import io.github.tweeter042.alarmclock.core.data.DataGraph
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.MissionAssetRepository
import io.github.tweeter042.alarmclock.core.model.repository.RoutineRepository
import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.repository.WorldClockRepository
import io.github.tweeter042.alarmclock.core.model.service.BackupManager
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.BuildInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.ChangelogRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.engine.AppRingUiLauncher
import io.github.tweeter042.alarmclock.engine.CompositeEngineHooks
import io.github.tweeter042.alarmclock.engine.LazyBriefingComposer
import io.github.tweeter042.alarmclock.engine.LazyCalendarSource
import io.github.tweeter042.alarmclock.engine.LazyEngineHooks
import io.github.tweeter042.alarmclock.engine.LazyHolidayProvider
import io.github.tweeter042.alarmclock.engine.LazyMusicLauncher
import io.github.tweeter042.alarmclock.engine.LazySmartHomeController
import io.github.tweeter042.alarmclock.engine.LazySpeaker
import io.github.tweeter042.alarmclock.engine.LazyWeatherProvider
import io.github.tweeter042.alarmclock.engine.LazyWearBridge
import io.github.tweeter042.alarmclock.engine.WidgetRefreshHooks
import io.github.tweeter042.alarmclock.feature.clock.remote.ClockRemoteControl
import io.github.tweeter042.alarmclock.feature.connected.ConnectedDependencies
import io.github.tweeter042.alarmclock.feature.connected.ConnectedServices
import io.github.tweeter042.alarmclock.feature.integrations.IntegrationServices
import io.github.tweeter042.alarmclock.feature.sleep.SleepDependencies
import io.github.tweeter042.alarmclock.feature.sleep.SleepServices
import io.github.tweeter042.alarmclock.feature.widgets.WidgetsApi
import io.github.tweeter042.alarmclock.icon.AppIconSwitcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * Builds the app's [AppGraph].
 *
 * Wired: build info, the app scope, every core:data repository, backup and changelog, the
 * launcher icon switcher, the real alarm engine (core:alarm) and its reliability checker, the
 * integrations (feature:integrations: weather, holidays, calendar, speech, briefing, quotes, news),
 * the connected devices (feature:connected: SmartThings, Galaxy Watch, Health Connect, music
 * apps) and bedtime (feature:sleep: reminder, Do Not Disturb, lights, battery check, sleep log).
 * The feature service sets are built before the engine, which takes their hooks and services
 * through [EngineDependencies].
 *
 * This runs on the main thread in `Application.onCreate` at every process start, also when an
 * alarm or the boot receiver (Direct Boot) starts the process, so it only constructs: the engine
 * and the health check get stand-ins (LazyIntegrations.kt) that create each integration and
 * connected-device member (HTTP clients, cache folders, Play services clients) on first use.
 */
object AppGraphFactory {
    private const val TAG = "AlarmClock/App"

    internal fun create(context: Context): DefaultAppGraph {
        val app = context.applicationContext ?: context
        val buildInfo = buildInfo()
        val data = DataGraph(app, buildInfo.versionName)
        val appScope = newAppScope()
        // Direct Boot safe: its caches live in device-protected storage. Started by the Application.
        val integrations = IntegrationServices(
            app,
            data.settings,
            data.holidays,
            data.locationAlarms,
            appScope,
            calendarRules = data.calendarRules,
            // Restored data not handled yet (backup/RestoredData) may carry another phone's calendar ids.
            calendarIdsAreThisPhones = { !RestoredData.isMarked(app) },
        )
        // The engine, the health check and the watch payloads get stand-ins (LazyIntegrations.kt):
        // each creates its real member on first use, never while the graph is built.
        val holidayProvider = LazyHolidayProvider { integrations.holidayProvider }
        // Built before the engine, which it reaches through engineRef (null until the engine exists).
        // Construction does no I/O (Direct Boot safe); the Application starts it once unlocked.
        val engineRef = AtomicReference<AlarmEngine?>(null)
        val connected = ConnectedServices(
            app,
            ConnectedDependencies(
                settings = data.settings,
                secrets = data.secrets,
                alarms = data.alarms,
                events = data.events,
                holidays = data.holidays,
                holidayProvider = holidayProvider,
                engine = { engineRef.get() },
                // Timers and the stopwatch shared with the watch: the watch's requests go through
                // feature:clock's controllers, exactly like the clock screens.
                timers = data.timers,
                stopwatch = data.stopwatch,
                clock = ClockRemoteControl(app, data.timers, data.stopwatch, data.settings) { engineRef.get() },
            ),
            appScope,
        )
        val wear = LazyWearBridge { connected.wear }
        // Built before the engine (it takes the hooks), which it reaches through engineRef too.
        // Construction does no I/O (Direct Boot safe); the Application starts it. SmartThings is a
        // provider so it is only created at bedtime, never while the graph is built.
        val sleep = SleepServices(
            app,
            SleepDependencies(
                settings = data.settings,
                events = data.events,
                smartHome = { connected.smartHome },
                engine = { engineRef.get() },
            ),
            appScope,
        )
        val engineDependencies = EngineDependencies(
            hooks = CompositeEngineHooks(
                listOf(
                    WidgetRefreshHooks(app),
                    LazyEngineHooks("IntegrationHooks") { integrations.hooks },
                    LazyEngineHooks("ConnectedHooks") { connected.hooks },
                    sleep.hooks,
                ),
            ),
            ringUi = AppRingUiLauncher,
            buildInfo = buildInfo,
            speaker = LazySpeaker { integrations.speaker },
            briefing = LazyBriefingComposer { integrations.briefing },
            weather = LazyWeatherProvider { integrations.weather },
            holidays = holidayProvider,
            // Throws when the calendar cannot be read (e.g. before the first unlock), so the
            // engine keeps the calendar alarms it planned instead of dropping them.
            calendar = LazyCalendarSource { integrations.engineCalendar },
            wear = wear,
            music = LazyMusicLauncher { connected.music },
        )
        val engine = DefaultAlarmEngine(app, data, engineDependencies)
        engineRef.set(engine)
        return DefaultAppGraph(
            buildInfo = buildInfo,
            appScope = appScope,
            data = data,
            // Dynamic shortcuts belong to the enabled launcher alias: republish them after a switch.
            appIcons = AppIconSwitcher(app) { appScope.launch { WidgetsApi.refreshAll(app) } },
            alarmEngine = engine,
            engineDependencies = engineDependencies,
            // A stand-in: SmartThings is created on the health check's first SmartThings call, not here.
            reliability = DefaultReliabilityChecker(app, data, engine, wear, LazySmartHomeController { connected.smartHome }),
            integrations = integrations,
            connected = connected,
            sleep = sleep,
        )
    }

    /** Version, build date and AI model name from BuildConfig (the model name comes from local.properties). */
    fun buildInfo(): BuildInfo = BuildInfo(
        applicationId = BuildConfig.APPLICATION_ID,
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        buildDate = BuildConfig.BUILD_DATE,
        aiModelName = BuildConfig.AI_MODEL_NAME,
        isDebug = BuildConfig.DEBUG,
    )

    /** Application-lifetime scope: one failing job never cancels the others, and failures are logged. */
    private fun newAppScope(): CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error ->
            Log.e(TAG, "Unhandled error in an app-scope job", error)
        },
    )
}

/**
 * The [AppGraph] implementation: core:data members are taken lazily from [data], the integration
 * members from [integrations], the connected-device members from [connected].
 */
internal class DefaultAppGraph(
    override val buildInfo: BuildInfo,
    override val appScope: CoroutineScope,
    private val data: DataGraph,
    override val appIcons: AppIconController,
    /** The concrete engine (receivers and services reach it through AlarmEngineHost). */
    val alarmEngine: DefaultAlarmEngine,
    /** What [alarmEngine] was given: hooks and stand-ins of the integration members (LazyIntegrations.kt). */
    val engineDependencies: EngineDependencies,
    override val reliability: ReliabilityChecker,
    /** feature:integrations; the Application calls [IntegrationServices.start]. */
    val integrations: IntegrationServices,
    /** feature:connected; the Application calls [ConnectedServices.start] once the user is unlocked. */
    val connected: ConnectedServices,
    /** feature:sleep (bedtime); the Application calls [SleepServices.start], also before the first unlock. */
    val sleep: SleepServices,
) : AppGraph {
    override val smartHome: SmartHomeController get() = connected.smartHome
    override val wear: WearBridge get() = connected.wear
    override val health: HealthSleepSource get() = connected.health
    override val music: MusicLauncher get() = connected.music
    override val weather: WeatherProvider get() = integrations.weather
    override val holidayProvider: HolidayProvider get() = integrations.holidayProvider
    override val calendar: CalendarSource get() = integrations.calendar
    override val speaker: Speaker get() = integrations.speaker
    override val briefing: BriefingComposer get() = integrations.briefing
    override val quotes: QuoteProvider get() = integrations.quotes
    override val news: NewsProvider get() = integrations.news
    override val engine: AlarmEngine get() = alarmEngine
    override val settings: SettingsRepository get() = data.settings
    override val secrets: SecretStore get() = data.secrets
    override val alarms: AlarmRepository get() = data.alarms
    override val holidays: HolidayRepository get() = data.holidays
    override val timers: TimerRepository get() = data.timers
    override val stopwatch: StopwatchRepository get() = data.stopwatch
    override val worldClocks: WorldClockRepository get() = data.worldClocks
    override val events: EventLogRepository get() = data.events
    override val routine: RoutineRepository get() = data.routine
    override val missionAssets: MissionAssetRepository get() = data.missionAssets
    override val calendarRules: CalendarRuleRepository get() = data.calendarRules
    override val locationAlarms: LocationAlarmRepository get() = data.locationAlarms
    override val backup: BackupManager get() = data.backupManager
    override val changelog: ChangelogRepository get() = data.changelog

    /** Engine-internal stores for core:alarm (not part of [AppGraph]). */
    val dataGraph: DataGraph get() = data
}
