package io.github.tweeter042.alarmclock.engine

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmEvent
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngineHooks
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.service.WatchTimers
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/*
 * Stand-ins the app hands to the alarm engine (EngineDependencies), its hooks and the health
 * check in place of the integration and connected-device members. The graph is built on the main
 * thread in Application.onCreate at every process start (also when an alarm or Direct Boot starts
 * the process); asking feature:integrations or feature:connected for a member there would create
 * it (HTTP clients, cache folders, Play services clients). A stand-in creates the real member on
 * its first call instead, on whatever thread the engine makes it, and forwards every call to it.
 *
 * Each one overrides every member of its interface, those with a default body included (a
 * missing override would silently answer the default): LazyIntegrationsTest checks that.
 */

/** Creates the real [T] on first use, once (thread-safe); a failed creation is retried on the next call. */
internal abstract class LazyStandIn<T : Any>(private val name: String, create: () -> T) {
    private val real = lazy(create)

    /** The real member, created on first use. */
    val delegate: T get() = real.value

    /** True once the real member has been created. */
    val isCreated: Boolean get() = real.isInitialized()

    /** For logs: the real member's class once it exists. */
    val label: String get() = if (isCreated) delegate.javaClass.simpleName else name

    override fun toString(): String = "$name (${if (isCreated) "created" else "not created yet"})"
}

internal class LazyEngineHooks(name: String, create: () -> AlarmEngineHooks) :
    LazyStandIn<AlarmEngineHooks>(name, create), AlarmEngineHooks {
    override suspend fun onPreAlarm(event: PreAlarmEvent, alarm: Alarm) = delegate.onPreAlarm(event, alarm)
    override suspend fun onRingStarted(ring: ActiveRing) = delegate.onRingStarted(ring)
    override suspend fun onRingUpdated(ring: ActiveRing) = delegate.onRingUpdated(ring)
    override suspend fun onRingFinished(ring: ActiveRing, outcome: RingOutcome) = delegate.onRingFinished(ring, outcome)
    override suspend fun onScheduleChanged(next: NextAlarm?, alarms: List<Alarm>) = delegate.onScheduleChanged(next, alarms)
    override suspend fun onSunriseStopped(alarmId: Long, occurrenceAt: Long) = delegate.onSunriseStopped(alarmId, occurrenceAt)
}

internal class LazySpeaker(create: () -> Speaker) : LazyStandIn<Speaker>("Speaker", create), Speaker {
    override suspend fun speak(text: String, languageTag: String, ratePercent: Int, useAlarmStream: Boolean): Boolean =
        delegate.speak(text, languageTag, ratePercent, useAlarmStream)

    override fun stop() = delegate.stop()
    override suspend fun isLanguageAvailable(languageTag: String): Boolean = delegate.isLanguageAvailable(languageTag)
}

internal class LazyBriefingComposer(create: () -> BriefingComposer) :
    LazyStandIn<BriefingComposer>("BriefingComposer", create), BriefingComposer {
    override suspend fun compose(alarm: Alarm, atMillis: Long, languageTag: String): Briefing =
        delegate.compose(alarm, atMillis, languageTag)
}

internal class LazyWeatherProvider(create: () -> WeatherProvider) :
    LazyStandIn<WeatherProvider>("WeatherProvider", create), WeatherProvider {
    override val latest: Flow<WeatherSnapshot?> get() = delegate.latest
    override suspend fun refresh(force: Boolean): Result<WeatherSnapshot> = delegate.refresh(force)
    override suspend fun cached(maxAgeMinutes: Int): WeatherSnapshot? = delegate.cached(maxAgeMinutes)
    override suspend fun conditionAt(atMillis: Long): Result<WeatherCondition> = delegate.conditionAt(atMillis)

    override suspend fun searchPlaces(query: String, languageTag: String): Result<List<PlaceResult>> =
        delegate.searchPlaces(query, languageTag)
}

internal class LazyHolidayProvider(create: () -> HolidayProvider) :
    LazyStandIn<HolidayProvider>("HolidayProvider", create), HolidayProvider {
    override suspend fun holidayDates(from: LocalDate, to: LocalDate): Set<LocalDate> = delegate.holidayDates(from, to)
    override suspend fun holidaysIn(year: Int): List<Holiday> = delegate.holidaysIn(year)
    override suspend fun importFromCalendars(): Result<Int> = delegate.importFromCalendars()
}

internal class LazyCalendarSource(create: () -> CalendarSource) :
    LazyStandIn<CalendarSource>("CalendarSource", create), CalendarSource {
    override fun hasPermission(): Boolean = delegate.hasPermission()
    override suspend fun calendars(): List<CalendarInfo> = delegate.calendars()

    override suspend fun events(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent> =
        delegate.events(fromMillis, toMillis, calendarIds)
}

internal class LazyWearBridge(create: () -> WearBridge) : LazyStandIn<WearBridge>("WearBridge", create), WearBridge {
    override val nodes: Flow<List<WearNode>> get() = delegate.nodes
    override suspend fun refreshNodes(): List<WearNode> = delegate.refreshNodes()
    override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) = delegate.syncAlarms(alarms, next)
    override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) = delegate.syncAppearance(themeId, paletteId, dark)
    override suspend fun ringStarted(ring: ActiveRing) = delegate.ringStarted(ring)
    override suspend fun ringSnoozed(ringId: String, until: Long) = delegate.ringSnoozed(ringId, until)
    override suspend fun ringStopped(ringId: String, outcome: RingOutcome) = delegate.ringStopped(ringId, outcome)

    override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) =
        delegate.startSmartWake(alarmId, occurrenceAt, windowStartAt)

    override val confirmsRinging: Boolean get() = delegate.confirmsRinging
    override fun watchRinging(): Flow<String> = delegate.watchRinging()
    override fun watchTimers(): Flow<WatchTimers> = delegate.watchTimers()
    override suspend fun sendWatchTimerAction(timerId: Long, action: RemoteTimerAction): Boolean = delegate.sendWatchTimerAction(timerId, action)
}

/** SmartThings for the health check: created on its first call (only while SmartThings is switched on). */
internal class LazySmartHomeController(create: () -> SmartHomeController) :
    LazyStandIn<SmartHomeController>("SmartHomeController", create), SmartHomeController {
    override val isConfigured: Flow<Boolean> get() = delegate.isConfigured
    override val connection: Flow<SmartHomeConnection> get() = delegate.connection
    override suspend fun testConnection(): Result<Unit> = delegate.testConnection()
    override suspend fun devices(): Result<List<SmartDevice>> = delegate.devices()
    override suspend fun scenes(): Result<List<SmartScene>> = delegate.scenes()
    override suspend fun runScene(sceneId: String): Result<Unit> = delegate.runScene(sceneId)
    override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = delegate.setSwitch(deviceIds, on)
    override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = delegate.setLevel(deviceIds, percent)

    override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> =
        delegate.setColorTemperature(deviceIds, kelvin)

    override suspend fun dimSlowly(deviceIds: List<String>, percent: Int, minutes: Int): Result<Unit> =
        delegate.dimSlowly(deviceIds, percent, minutes)
}

internal class LazyMusicLauncher(create: () -> MusicLauncher) : LazyStandIn<MusicLauncher>("MusicLauncher", create), MusicLauncher {
    override fun installedTargets(): List<OpenAppTarget> = delegate.installedTargets()
    override fun launch(context: Context, target: OpenAppTarget): Boolean = delegate.launch(context, target)
    override suspend fun startSpotifyPlayback(uri: String): Boolean = delegate.startSpotifyPlayback(uri)
    override fun stopSpotifyPlayback() = delegate.stopSpotifyPlayback()
    override fun spotifyPlaying(): Flow<Boolean> = delegate.spotifyPlaying()
}
