package io.github.tweeter042.alarmclock.feature.sleep.testing

import android.app.Application
import android.content.Context
import android.content.Intent
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.AppGraphProvider
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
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
import io.github.tweeter042.alarmclock.core.model.service.BackupSummary
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.BuildInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.ChangelogEntry
import io.github.tweeter042.alarmclock.core.model.service.ChangelogRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BatteryReader
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BatteryStatus
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeAlarmScheduler
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeNotifier
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeStateStore
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeTrigger
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeTriggerKind
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.DndControl
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.InterruptionMode
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.ReminderContent
import io.github.tweeter042.alarmclock.feature.sleep.sounds.PlayRequest
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SleepSoundPlayer
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SleepTimerMath
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundPlaybackState
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> get() = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) = state.update(transform)
}

/** In-memory event log with sleep logs (half-open ranges like Room). */
class FakeEventLogRepository(events: List<AlarmEvent> = emptyList(), logs: List<SleepLog> = emptyList()) : EventLogRepository {
    val eventsState = MutableStateFlow(events)
    val logsState = MutableStateFlow(logs)
    private var nextId = 1000L

    override suspend fun insert(event: AlarmEvent): Long {
        val id = if (event.id > 0) event.id else nextId++
        eventsState.update { list -> list.filter { it.id != id } + event.copy(id = id) }
        return id
    }

    override suspend fun update(event: AlarmEvent) = eventsState.update { list -> list.map { if (it.id == event.id) event else it } }

    override fun observeBetween(fromMillis: Long, toMillis: Long): Flow<List<AlarmEvent>> =
        eventsState.map { list -> list.filter { it.occurrenceAt in fromMillis until toMillis } }

    override suspend fun between(fromMillis: Long, toMillis: Long): List<AlarmEvent> =
        eventsState.value.filter { it.occurrenceAt in fromMillis until toMillis }

    override suspend fun insertSleepLog(log: SleepLog): Long {
        val id = if (log.id > 0) log.id else nextId++
        logsState.update { list -> list.filter { it.id != id } + log.copy(id = id) }
        return id
    }

    override fun observeSleepLogs(fromMillis: Long, toMillis: Long): Flow<List<SleepLog>> =
        logsState.map { list -> list.filter { it.wakeAt in fromMillis until toMillis } }

    override suspend fun prune(beforeMillis: Long) = Unit
}

/** An [AlarmEngine] with a settable next alarm; everything else is inert. */
class FakeAlarmEngine(next: NextAlarm? = null) : AlarmEngine {
    val next = MutableStateFlow(next)
    override val activeRing: StateFlow<ActiveRing?> = MutableStateFlow(null)
    override val nextAlarm: StateFlow<NextAlarm?> get() = next
    override suspend fun rescheduleAll(reason: String) = Unit
    override suspend fun nextOccurrenceOf(alarmId: Long): Long? = null
    override suspend fun skipNext(alarmId: Long) = Unit
    override suspend fun clearSkip(alarmId: Long) = Unit
    override suspend fun dismissUpcoming(alarmId: Long) = Unit
    override suspend fun startNap(minutes: Int, template: Alarm?): Long = 0L
    override suspend fun testRing(alarm: Alarm, delaySeconds: Int) = Unit
    override suspend fun snooze(ringId: String): Boolean = false
    override suspend fun dismiss(ringId: String, outcome: RingOutcome) = Unit
    override suspend fun startMission(ringId: String) = Unit
    override fun onMissionInteraction(ringId: String) = Unit
    override suspend fun completeMission(ringId: String) = Unit
    override suspend fun abandonMission(ringId: String) = Unit
    override suspend fun confirmAwake(ringId: String) = Unit
    override suspend fun scheduleTimer(timerId: Long, endAt: Long) = Unit
    override suspend fun cancelTimer(timerId: Long) = Unit
    override suspend fun triggerNow(kind: RingKind, sourceId: Long, alarm: Alarm) = Unit
    override suspend fun integrityReport(repair: Boolean): IntegrityReport = IntegrityReport(0, 0, emptyList(), false, true, 0L)
}

class FakeAlarmRepository(alarms: List<Alarm> = emptyList()) : AlarmRepository {
    val alarmsState = MutableStateFlow(alarms)
    override fun observeAlarms(): Flow<List<Alarm>> = alarmsState
    override fun observeAlarm(id: Long): Flow<Alarm?> = alarmsState.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getAlarm(id: Long): Alarm? = alarmsState.value.firstOrNull { it.id == id }
    override suspend fun getAlarms(): List<Alarm> = alarmsState.value
    override suspend fun upsert(alarm: Alarm): Long = alarm.id
    override suspend fun delete(id: Long) = Unit
    override suspend fun setEnabled(id: Long, enabled: Boolean) = Unit
    override suspend fun update(id: Long, transform: (Alarm) -> Alarm) = Unit
    override fun observeGroups(): Flow<List<AlarmGroup>> = flowOf(emptyList())
    override suspend fun getGroups(): List<AlarmGroup> = emptyList()
    override suspend fun upsertGroup(group: AlarmGroup): Long = 0L
    override suspend fun deleteGroup(id: Long) = Unit
    override suspend fun setGroupEnabled(id: Long, enabled: Boolean) = Unit
}

class FakeHealthSleepSource(
    var availability: HealthAvailability = HealthAvailability.AVAILABLE,
    var permitted: Boolean = true,
    var sessions: List<SleepSessionInfo> = emptyList(),
    var failure: Throwable? = null,
) : HealthSleepSource {
    var reads = 0
    override fun availability(): HealthAvailability = availability
    override suspend fun hasPermissions(): Boolean = permitted
    override suspend fun sleepSessions(fromMillis: Long, toMillis: Long): Result<List<SleepSessionInfo>> {
        reads++
        failure?.let { return Result.failure(it) }
        return Result.success(sessions.filter { it.end >= fromMillis && it.start <= toMillis })
    }
}

class FakeWearBridge(nodes: List<WearNode> = emptyList()) : WearBridge {
    val nodesState = MutableStateFlow(nodes)
    override val nodes: Flow<List<WearNode>> get() = nodesState
    override suspend fun refreshNodes(): List<WearNode> = nodesState.value
    override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) = Unit
    override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) = Unit
    override suspend fun ringStarted(ring: ActiveRing) = Unit
    override suspend fun ringSnoozed(ringId: String, until: Long) = Unit
    override suspend fun ringStopped(ringId: String, outcome: RingOutcome) = Unit
    override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) = Unit
}

/** Records dimming calls; [failWith] makes them fail, [configured] drives the device picker. */
class FakeSmartHome(configured: Boolean = false) : SmartHomeController {
    val levelCalls = mutableListOf<Pair<List<String>, Int>>()

    /** Slow dims asked for: lights, level, minutes. */
    val dimCalls = mutableListOf<Triple<List<String>, Int, Int>>()
    var failWith: Throwable? = null
    val configuredState = MutableStateFlow(configured)
    override val isConfigured: Flow<Boolean> get() = configuredState
    override suspend fun testConnection(): Result<Unit> = Result.success(Unit)
    override suspend fun devices(): Result<List<SmartDevice>> = Result.success(emptyList())
    override suspend fun scenes(): Result<List<SmartScene>> = Result.success(emptyList())
    override suspend fun runScene(sceneId: String): Result<Unit> = Result.success(Unit)
    override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = Result.success(Unit)
    override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> {
        levelCalls += deviceIds to percent
        return failWith?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.success(Unit)

    override suspend fun dimSlowly(deviceIds: List<String>, percent: Int, minutes: Int): Result<Unit> {
        dimCalls += Triple(deviceIds, percent, minutes)
        return failWith?.let { Result.failure(it) } ?: Result.success(Unit)
    }
}

class FakeScheduler : BedtimeAlarmScheduler {
    val scheduled = mutableMapOf<BedtimeTriggerKind, BedtimeTrigger>()
    val cancelled = mutableListOf<BedtimeTriggerKind>()
    override fun schedule(trigger: BedtimeTrigger) {
        scheduled[trigger.kind] = trigger
    }

    override fun cancel(kind: BedtimeTriggerKind) {
        scheduled.remove(kind)
        cancelled += kind
    }
}

class FakeNotifier : BedtimeNotifier {
    val reminders = mutableListOf<ReminderContent>()
    val batteryWarnings = mutableListOf<Pair<Int, Long?>>()
    var cancels = 0
    override fun showReminder(content: ReminderContent, region: RegionSettings) {
        reminders += content
    }

    override fun showLowBattery(levelPercent: Int, alarmAt: Long?, region: RegionSettings) {
        batteryWarnings += levelPercent to alarmAt
    }

    override fun cancelReminder() {
        cancels++
    }
}

class FakeDnd(
    var access: Boolean = true,
    var mode: InterruptionMode = InterruptionMode.ALL,
    var alarmsAllowed: Boolean = true,
    var refuse: Boolean = false,
) : DndControl {
    val sets = mutableListOf<InterruptionMode>()
    override fun hasAccess(): Boolean = access
    override fun current(): InterruptionMode = mode
    override fun alarmsAllowedInPriority(): Boolean = alarmsAllowed
    override fun set(mode: InterruptionMode): Boolean {
        if (refuse || !access) return false
        sets += mode
        this.mode = mode
        return true
    }
}

class FakeBattery(var status: BatteryStatus = BatteryStatus(80, charging = false)) : BatteryReader {
    override fun read(): BatteryStatus = status
}

class FakeStateStore : BedtimeStateStore {
    override var ownedDndMode: InterruptionMode? = null
    override var lastBedtimeHandled: Long = 0L
}

/** A [SleepSoundPlayer] that applies commands to its state like the service does. */
class FakeSleepSoundPlayer(initial: SoundPlaybackState = SoundPlaybackState(), private val now: () -> Long = { 0L }) : SleepSoundPlayer {
    val stateFlow = MutableStateFlow(initial)
    val commands = mutableListOf<String>()
    var closed = false
    override val state: StateFlow<SoundPlaybackState> get() = stateFlow

    override fun play(request: PlayRequest) {
        commands += "play:${request.sound}"
        stateFlow.value = SoundPlaybackState(
            status = SoundStatus.PLAYING,
            sound = request.sound,
            volumePercent = request.volumePercent,
            timerMinutes = request.timerMinutes,
            fadeOutSeconds = request.fadeOutSeconds,
            endsAt = SleepTimerMath.endAt(now(), request.timerMinutes),
        )
    }

    override fun stop() {
        commands += "stop"
        stateFlow.update { it.copy(status = SoundStatus.IDLE, endsAt = null) }
    }

    override fun pause() {
        commands += "pause"
        stateFlow.update { it.copy(status = SoundStatus.PAUSED) }
    }

    override fun resume() {
        commands += "resume"
        stateFlow.update { it.copy(status = SoundStatus.PLAYING) }
    }

    override fun setSound(sound: SleepSound) {
        commands += "sound:$sound"
        stateFlow.update { it.copy(sound = sound) }
    }

    override fun setVolume(percent: Int) {
        commands += "volume:$percent"
        stateFlow.update { it.copy(volumePercent = percent) }
    }

    override fun setTimer(minutes: Int) {
        commands += "timer:$minutes"
        stateFlow.update { it.copy(timerMinutes = minutes) }
    }

    override fun setFadeOut(seconds: Int) {
        commands += "fade:$seconds"
        stateFlow.update { it.copy(fadeOutSeconds = seconds) }
    }

    override fun extend() {
        commands += "extend"
    }

    override fun close() {
        closed = true
    }
}

/** A complete [AppGraph]: the members this module uses are fakes; the rest is inert. */
class FakeAppGraph(
    override val settings: FakeSettingsRepository = FakeSettingsRepository(),
    override val engine: FakeAlarmEngine = FakeAlarmEngine(),
    override val alarms: FakeAlarmRepository = FakeAlarmRepository(),
    override val events: FakeEventLogRepository = FakeEventLogRepository(),
    override val health: FakeHealthSleepSource = FakeHealthSleepSource(),
    override val wear: FakeWearBridge = FakeWearBridge(),
    override val smartHome: FakeSmartHome = FakeSmartHome(),
) : AppGraph {
    override val buildInfo = BuildInfo("io.github.tweeter042.alarmclock", "1.0.0", 1, "2026-11-29T09:00:00+07:00", "", isDebug = true)

    /** Unconfined: work launched by receivers finishes before onReceive returns. */
    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    override val secrets: SecretStore = object : SecretStore {
        override suspend fun get(key: String): String? = null
        override suspend fun put(key: String, value: String?) = Unit
    }
    override val holidays: HolidayRepository = object : HolidayRepository {
        override fun observeAll(): Flow<List<Holiday>> = flowOf(emptyList())
        override suspend fun between(from: LocalDate, to: LocalDate): List<Holiday> = emptyList()
        override suspend fun upsert(holiday: Holiday): Long = 0L
        override suspend fun delete(id: Long) = Unit
        override suspend fun replaceSource(source: HolidaySource, holidays: List<Holiday>) = Unit
    }
    override val timers: TimerRepository = object : TimerRepository {
        override fun observeTimers(): Flow<List<TimerModel>> = flowOf(emptyList())
        override suspend fun getTimer(id: Long): TimerModel? = null
        override suspend fun upsert(timer: TimerModel): Long = 0L
        override suspend fun delete(id: Long) = Unit
        override fun observePresets(): Flow<List<TimerPreset>> = flowOf(emptyList())
        override suspend fun upsertPreset(preset: TimerPreset): Long = 0L
        override suspend fun deletePreset(id: Long) = Unit
    }
    override val stopwatch: StopwatchRepository = object : StopwatchRepository {
        override val state: Flow<StopwatchState> = flowOf(StopwatchState())
        override suspend fun current(): StopwatchState = StopwatchState()
        override suspend fun update(transform: (StopwatchState) -> StopwatchState) = Unit
    }
    override val worldClocks: WorldClockRepository = object : WorldClockRepository {
        override fun observe(): Flow<List<WorldClock>> = flowOf(emptyList())
        override suspend fun upsert(clock: WorldClock): Long = 0L
        override suspend fun delete(id: Long) = Unit
        override suspend fun reorder(ids: List<Long>) = Unit
    }
    override val routine: RoutineRepository = object : RoutineRepository {
        override fun observeItems(): Flow<List<MorningRoutineItem>> = flowOf(emptyList())
        override suspend fun upsert(item: MorningRoutineItem): Long = 0L
        override suspend fun delete(id: Long) = Unit
        override suspend fun reorder(ids: List<Long>) = Unit
    }
    override val missionAssets: MissionAssetRepository = object : MissionAssetRepository {
        override fun observeCodes(): Flow<List<RegisteredCode>> = flowOf(emptyList())
        override suspend fun getCodes(ids: List<Long>): List<RegisteredCode> = emptyList()
        override suspend fun upsertCode(code: RegisteredCode): Long = 0L
        override suspend fun deleteCode(id: Long) = Unit
        override fun observePhotoTargets(): Flow<List<PhotoTarget>> = flowOf(emptyList())
        override suspend fun getPhotoTargets(ids: List<Long>): List<PhotoTarget> = emptyList()
        override suspend fun upsertPhotoTarget(target: PhotoTarget): Long = 0L
        override suspend fun deletePhotoTarget(id: Long) = Unit
    }
    override val calendarRules: CalendarRuleRepository = object : CalendarRuleRepository {
        override fun observe(): Flow<List<CalendarAlarmRule>> = flowOf(emptyList())
        override suspend fun getAll(): List<CalendarAlarmRule> = emptyList()
        override suspend fun get(id: Long): CalendarAlarmRule? = null
        override suspend fun upsert(rule: CalendarAlarmRule): Long = 0L
        override suspend fun delete(id: Long) = Unit
    }
    override val locationAlarms: LocationAlarmRepository = object : LocationAlarmRepository {
        override fun observe(): Flow<List<LocationAlarm>> = flowOf(emptyList())
        override suspend fun getAll(): List<LocationAlarm> = emptyList()
        override suspend fun get(id: Long): LocationAlarm? = null
        override suspend fun upsert(alarm: LocationAlarm): Long = 0L
        override suspend fun delete(id: Long) = Unit
    }
    override val backup: BackupManager = object : BackupManager {
        override suspend fun exportTo(out: OutputStream): Result<BackupSummary> = Result.failure(UnsupportedOperationException())
        override suspend fun importFrom(input: InputStream, replace: Boolean): Result<BackupSummary> = Result.failure(UnsupportedOperationException())
        override suspend fun autoBackupNow(): Result<String> = Result.failure(UnsupportedOperationException())
    }
    override val changelog: ChangelogRepository = object : ChangelogRepository {
        override suspend fun entries(): List<ChangelogEntry> = emptyList()
        override suspend fun entryFor(versionCode: Int): ChangelogEntry? = null
    }
    override val appIcons: AppIconController = object : AppIconController {
        override val available: List<AppIconVariant> = AppIconVariant.entries
        override fun current(): AppIconVariant = AppIconVariant.entries.first()
        override fun set(variant: AppIconVariant) = Unit
    }
    override val reliability: ReliabilityChecker = object : ReliabilityChecker {
        override suspend fun check(): List<HealthItem> = emptyList()
        override fun fixIntents(context: Context, id: HealthItemId): List<Intent> = emptyList()
        override suspend fun setManualConfirmed(id: HealthItemId, confirmed: Boolean) = Unit
        override fun isSamsungDevice(): Boolean = true
    }
    override val weather: WeatherProvider = object : WeatherProvider {
        override val latest: Flow<WeatherSnapshot?> = flowOf(null)
        override suspend fun refresh(force: Boolean): Result<WeatherSnapshot> = Result.failure(UnsupportedOperationException())
        override suspend fun cached(maxAgeMinutes: Int): WeatherSnapshot? = null
        override suspend fun conditionAt(atMillis: Long) = Result.failure<io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition>(UnsupportedOperationException())
        override suspend fun searchPlaces(query: String, languageTag: String): Result<List<PlaceResult>> = Result.success(emptyList())
    }
    override val holidayProvider: HolidayProvider = object : HolidayProvider {
        override suspend fun holidayDates(from: LocalDate, to: LocalDate): Set<LocalDate> = emptySet()
        override suspend fun holidaysIn(year: Int): List<Holiday> = emptyList()
        override suspend fun importFromCalendars(): Result<Int> = Result.success(0)
    }
    override val calendar: CalendarSource = object : CalendarSource {
        override fun hasPermission(): Boolean = false
        override suspend fun calendars(): List<CalendarInfo> = emptyList()
        override suspend fun events(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent> = emptyList()
    }
    override val speaker: Speaker = object : Speaker {
        override suspend fun speak(text: String, languageTag: String, ratePercent: Int, useAlarmStream: Boolean): Boolean = false
        override fun stop() = Unit
        override suspend fun isLanguageAvailable(languageTag: String): Boolean = false
    }
    override val briefing: BriefingComposer = object : BriefingComposer {
        override suspend fun compose(alarm: Alarm, atMillis: Long, languageTag: String): Briefing = Briefing("", null, emptyList(), null, emptyList())
    }
    override val quotes: QuoteProvider = object : QuoteProvider {
        override fun quoteOfTheDay(date: LocalDate, languageTag: String): Quote = Quote("")
    }
    override val news: NewsProvider = object : NewsProvider {
        override suspend fun headlines(limit: Int): Result<List<NewsHeadline>> = Result.success(emptyList())
    }
    override val music: MusicLauncher = object : MusicLauncher {
        override fun installedTargets(): List<OpenAppTarget> = emptyList()
        override fun launch(context: Context, target: OpenAppTarget): Boolean = false
        override suspend fun startSpotifyPlayback(uri: String): Boolean = false
        override fun stopSpotifyPlayback() = Unit
    }
}

/** Robolectric application that serves a swappable [FakeAppGraph] (receivers and services reach it via appGraph()). */
class TestSleepApplication : Application(), AppGraphProvider {
    var graph: FakeAppGraph = FakeAppGraph()
    override val appGraph: AppGraph get() = graph
}
