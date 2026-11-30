package io.github.tweeter042.alarmclock.feature.connected

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppColors
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngineHooks
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.PhoneClockControl
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.DYNAMIC_PALETTE_ID
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.connected.health.HealthConnectSleepSource
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.isUserUnlockedSafe
import io.github.tweeter042.alarmclock.feature.connected.music.AppMusicLauncher
import io.github.tweeter042.alarmclock.feature.connected.smartthings.PrefsSmartThingsLocalStore
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsController
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsTokenWorker
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsApi
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsAuth
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsEndpoints
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.smartThingsHttpClient
import io.github.tweeter042.alarmclock.feature.connected.sunrise.LightDimmer
import io.github.tweeter042.alarmclock.feature.connected.sunrise.SmartThingsDimBackend
import io.github.tweeter042.alarmclock.feature.connected.sunrise.SmartThingsSunriseBackend
import io.github.tweeter042.alarmclock.feature.connected.sunrise.SunriseLights
import io.github.tweeter042.alarmclock.feature.connected.wear.GmsWearDataLayer
import io.github.tweeter042.alarmclock.feature.connected.wear.PhoneClockSync
import io.github.tweeter042.alarmclock.feature.connected.wear.PhoneWearBridge
import io.github.tweeter042.alarmclock.feature.connected.wear.PrefsWearSyncStore
import io.github.tweeter042.alarmclock.feature.connected.wear.WatchMessageHandler
import io.github.tweeter042.alarmclock.feature.connected.wear.WearPayloadBuilder
import io.github.tweeter042.alarmclock.feature.connected.wear.WearSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What :feature:connected needs from the rest of the app.
 *
 * @property engine the alarm engine. It is created after these services (it takes their
 *   [ConnectedServices.hooks]), so it is passed as a provider; it may return null while not ready.
 * @property holidayProvider holiday dates (feature:integrations); when null the enabled holidays of
 *   [holidays] are used, like the engine does.
 * @property timers the phone's timers, published for the watch; null = the watch sees none.
 * @property stopwatch the phone's stopwatch, shared with the watch; null = not shared.
 * @property clock applies the watch's requests for phone timers and takes over the watch's
 *   stopwatch (feature:clock's ClockRemoteControl); the default changes nothing.
 */
class ConnectedDependencies(
    val settings: SettingsRepository,
    val secrets: SecretStore,
    val alarms: AlarmRepository,
    val events: EventLogRepository,
    val holidays: HolidayRepository,
    val holidayProvider: HolidayProvider? = null,
    val engine: () -> AlarmEngine?,
    val timers: TimerRepository? = null,
    val stopwatch: StopwatchRepository? = null,
    val clock: PhoneClockControl = PhoneClockControl.None,
)

/** Implemented by the Application so this module's services and activities find [ConnectedServices]. */
interface ConnectedServicesHost {
    val connectedServices: ConnectedServices
}

/**
 * SmartThings, the Galaxy Watch bridge (phone side), Health Connect and music apps, built once by
 * the app:
 *
 * ```
 * val connected = ConnectedServices(app, ConnectedDependencies(settings, secrets, alarms, events, holidays, holidayProvider) { engine }, appScope)
 * // AppGraph: smartHome = connected.smartHome, wear = connected.wear, health = connected.health, music = connected.music
 * // Engine:   hooks += connected.hooks; EngineDependencies(wear = connected.wear, music = connected.music)
 * // After the first unlock (Application.onCreate when unlocked): connected.start()
 * ```
 *
 * Construction does no I/O and is safe in Direct Boot; nothing here is needed for an alarm to ring.
 */
class ConnectedServices(
    context: Context,
    private val deps: ConnectedDependencies,
    private val appScope: CoroutineScope,
) {
    private val appContext: Context = context.applicationContext ?: context
    private val started = AtomicBoolean(false)
    private val settingsState = MutableStateFlow<AppSettings?>(null)

    internal val notifier = ConnectedNotifier(appContext)
    internal val endpoints = SmartThingsEndpoints()

    private val http by lazy { smartThingsHttpClient() }

    internal val smartThingsAuth: SmartThingsAuth by lazy {
        SmartThingsAuth(deps.settings, deps.secrets, http, endpoints, System::currentTimeMillis)
    }

    internal val smartThings: SmartThingsController by lazy {
        SmartThingsController(
            settings = deps.settings,
            secrets = deps.secrets,
            local = PrefsSmartThingsLocalStore(appContext),
            api = SmartThingsApi(http, smartThingsAuth, endpoints),
            auth = smartThingsAuth,
            endpoints = endpoints,
        ).also { it.owner = this }
    }

    private val wearDataLayer by lazy { GmsWearDataLayer(appContext) }

    internal val wearBridge: PhoneWearBridge by lazy {
        PhoneWearBridge(
            dataLayer = wearDataLayer,
            settings = deps.settings,
            payloads = WearPayloadBuilder(appContext, deps.settings, deps.alarms, deps.events, ::holidayDates, deps.engine),
            palette = ::watchPalette,
            syncStore = PrefsWearSyncStore(appContext),
            scope = appScope,
            engine = deps.engine,
            clocks = { clockSync },
        )
    }

    internal val wearSync: WearSync by lazy {
        WearSync(wearBridge, deps.settings, appScope) { wearDataLayer.watchChanges() }
    }

    /** Timers and the stopwatch shared with the watch. */
    internal val clockSync: PhoneClockSync by lazy {
        PhoneClockSync(
            dataLayer = wearDataLayer,
            settings = deps.settings,
            timers = deps.timers,
            stopwatch = deps.stopwatch,
            control = { deps.clock },
            watchNodes = { wearBridge.nodes },
            refreshNodes = { wearBridge.refreshNodes() },
            scope = appScope,
        )
    }

    internal val watchMessages: WatchMessageHandler by lazy {
        WatchMessageHandler(
            engine = deps.engine,
            alarms = deps.alarms,
            syncEverything = { wearSync.syncEverything() },
            reportRinging = wearBridge::watchReportedRinging,
            scope = appScope,
            timerAction = { id, action -> clockSync.applyWatchRequest(id, action) },
            alarmDefaults = { deps.settings.current().alarmDefaults },
        )
    }

    internal val sunrise: SunriseLights by lazy {
        SunriseLights(appContext, SmartThingsSunriseBackend(smartThings), deps.alarms, deps.engine, notifier, appScope)
    }

    /** Bedtime lights (`SmartHomeController.dimSlowly`, called by feature:sleep). */
    internal val dimmer: LightDimmer by lazy {
        LightDimmer(appContext, SmartThingsDimBackend(smartThings), notifier, appScope)
    }

    /** SmartThings scenes and lights (`AppGraph.smartHome`). */
    val smartHome: SmartHomeController get() = smartThings

    /** Galaxy Watch bridge (`AppGraph.wear`, `EngineDependencies.wear`). */
    val wear: WearBridge get() = wearBridge

    /** Health Connect sleep (`AppGraph.health`). */
    val health: HealthSleepSource by lazy { HealthConnectSleepSource(appContext) }

    /** Music apps and experimental Spotify playback (`AppGraph.music`, `EngineDependencies.music`). */
    val music: MusicLauncher by lazy { AppMusicLauncher(appContext) }

    /** Add to the engine's hooks (CompositeEngineHooks). */
    val hooks: AlarmEngineHooks by lazy { ConnectedHooks(smartThings, Targets()) }

    /** The latest settings (for notifications built outside a coroutine); null until [start]. */
    val settingsSnapshot: StateFlow<AppSettings?> get() = settingsState.asStateFlow()

    /**
     * Starts the background parts: notification channels, watch sync (alarms after every
     * reschedule, appearance on theme changes, timers and the stopwatch after every change) and the
     * SmartThings token keep-alive. Call once after the user unlocked the phone (it does nothing
     * before). Idempotent.
     */
    fun start() {
        if (!appContext.isUserUnlockedSafe()) {
            ConnLog.i(ConnLog.HOOKS, "Connected services wait for the first unlock")
            return
        }
        if (!started.compareAndSet(false, true)) return
        notifier.ensureChannels()
        appScope.launch {
            deps.settings.settings
                .catch { e -> if (e is CancellationException) throw e else ConnLog.w(ConnLog.HOOKS, "Settings unreadable", e) }
                .collect { settingsState.value = it }
        }
        wearSync.start()
        clockSync.start()
        scheduleTokenKeepAlive()
    }

    internal suspend fun smartThingsSettings() = deps.settings.current().smartThings

    internal suspend fun secretsHave(key: String): Boolean = deps.secrets.get(key) != null

    private fun scheduleTokenKeepAlive() {
        runCatching {
            val request = PeriodicWorkRequestBuilder<SmartThingsTokenWorker>(KEEP_ALIVE_DAYS, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(SmartThingsTokenWorker.NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }.onFailure { ConnLog.w(ConnLog.SMART_THINGS, "Token keep-alive not scheduled", it) }
    }

    private suspend fun holidayDates(from: java.time.LocalDate, to: java.time.LocalDate): Set<java.time.LocalDate> =
        deps.holidayProvider?.holidayDates(from, to)
            ?: deps.holidays.between(from, to).filter { it.enabled }.mapTo(HashSet()) { it.date }

    /** Palette colours for the watch; the Material You wallpaper palette is resolved on the phone. */
    private fun watchPalette(themeId: ThemeId, paletteId: String, dark: Boolean): PaletteColors {
        val palette = ThemeCatalog.palette(themeId, paletteId)
        if (themeId == ThemeId.MATERIAL_YOU && palette.id == DYNAMIC_PALETTE_ID) {
            runCatching {
                val scheme = if (dark) dynamicDarkColorScheme(appContext) else dynamicLightColorScheme(appContext)
                return AppColors.paletteFromScheme(scheme, dark)
            }
        }
        return if (dark) palette.dark else palette.light
    }

    /** The hooks' targets: the real watch bridge, sunrise lights and notices. */
    private inner class Targets : ConnectedTargets {
        override suspend fun watchRingStarted(ring: ActiveRing) = wearBridge.ringStarted(ring)
        override suspend fun watchRingSnoozed(ring: ActiveRing) = wearBridge.ringSnoozed(ring)
        override suspend fun watchRingStopped(ring: ActiveRing, outcome: RingOutcome) = wearBridge.ringStopped(ring, outcome)
        override suspend fun watchSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) =
            wearBridge.startSmartWake(alarmId, occurrenceAt, windowStartAt)
        override fun syncWatchAlarms(alarms: List<Alarm>, next: NextAlarm?) = wearSync.requestAlarms(alarms, next)
        override suspend fun beginSunrise(alarm: Alarm, occurrenceAt: Long) = sunrise.begin(alarm, occurrenceAt)
        override fun sunriseRingStarted(alarmId: Long) = sunrise.ringStarted(alarmId)
        override fun stopSunrise(alarmId: Long) = sunrise.stop(alarmId)
        override fun sunriseStopped(alarmId: Long, occurrenceAt: Long) = sunrise.stopOccurrence(alarmId, occurrenceAt)
        override fun sceneFailed(error: Throwable) = notifier.showFailure(ConnectedNotifier.Failure.SCENE, error)
    }

    private companion object {
        const val KEEP_ALIVE_DAYS = 3L
    }
}

/**
 * The app's [ConnectedServices], for this module's services, receivers and activities: from the
 * Application ([ConnectedServicesHost]) or, failing that, through the SmartThings controller the
 * app graph holds. Null in tests or if the app has not wired this module.
 */
internal fun Context.connectedServices(): ConnectedServices? {
    val app = applicationContext ?: this
    (app as? ConnectedServicesHost)?.let { host -> return runCatching { host.connectedServices }.getOrNull() }
    return runCatching { (app.appGraph().smartHome as? SmartThingsController)?.owner }.getOrNull()
}
