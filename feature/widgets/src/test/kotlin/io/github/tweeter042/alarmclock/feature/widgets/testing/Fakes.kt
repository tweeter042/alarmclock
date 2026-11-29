package io.github.tweeter042.alarmclock.feature.widgets.testing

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
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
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
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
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
import io.github.tweeter042.alarmclock.core.model.alarm.AlarmScheduleCalculator
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating
import java.time.Instant
import java.time.ZoneId


/** A fixed clock for tests: Sunday 29 November 2026, 22:30 in Bangkok, unless moved. */
class TestClock(var now: Long = SAMPLE_NOW, val zone: ZoneId = ZoneId.of("Asia/Bangkok")) {
    fun at(date: LocalDate, hour: Int, minute: Int): Long = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    companion object {
        /** Sunday 29 November 2026, 22:30 (Asia/Bangkok). */
        const val SAMPLE_NOW: Long = 1_795_966_200_000L
    }
}

class FakeAlarmRepository(alarms: List<Alarm> = emptyList(), groups: List<AlarmGroup> = emptyList()) : AlarmRepository {
    val alarmsState = MutableStateFlow(alarms)
    val groupsState = MutableStateFlow(groups)
    private var nextId = (alarms.maxOfOrNull { it.id } ?: 0L) + 1
    private var nextGroupId = (groups.maxOfOrNull { it.id } ?: 0L) + 1
    val enabledChanges = mutableListOf<Pair<Long, Boolean>>()

    private fun sorted(list: List<Alarm>) = list.sortedWith(compareBy({ it.time.minuteOfDay }, { it.id }))

    override fun observeAlarms(): Flow<List<Alarm>> = alarmsState.map(::sorted)
    override fun observeAlarm(id: Long): Flow<Alarm?> = alarmsState.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getAlarm(id: Long): Alarm? = alarmsState.value.firstOrNull { it.id == id }
    override suspend fun getAlarms(): List<Alarm> = sorted(alarmsState.value)

    override suspend fun upsert(alarm: Alarm): Long {
        val id = if (alarm.id > 0) alarm.id else nextId++
        if (id >= nextId) nextId = id + 1
        alarmsState.update { list -> list.filter { it.id != id } + alarm.copy(id = id) }
        return id
    }

    override suspend fun delete(id: Long) = alarmsState.update { list -> list.filter { it.id != id } }

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        enabledChanges += id to enabled
        update(id) { it.copy(enabled = enabled) }
    }

    override suspend fun update(id: Long, transform: (Alarm) -> Alarm) {
        alarmsState.update { list -> list.map { if (it.id == id) transform(it).copy(id = id) else it } }
    }

    override fun observeGroups(): Flow<List<AlarmGroup>> = groupsState.map { list -> list.sortedWith(compareBy({ it.sortOrder }, { it.id })) }
    override suspend fun getGroups(): List<AlarmGroup> = groupsState.value.sortedWith(compareBy({ it.sortOrder }, { it.id }))

    override suspend fun upsertGroup(group: AlarmGroup): Long {
        val id = if (group.id > 0) group.id else nextGroupId++
        if (id >= nextGroupId) nextGroupId = id + 1
        groupsState.update { list -> list.filter { it.id != id } + group.copy(id = id) }
        return id
    }

    override suspend fun deleteGroup(id: Long) {
        alarmsState.update { list -> list.map { if (it.groupId == id) it.copy(groupId = null) else it } }
        groupsState.update { list -> list.filter { it.id != id } }
    }

    override suspend fun setGroupEnabled(id: Long, enabled: Boolean) =
        groupsState.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
}

/** In-memory timers and presets with ids. */
class FakeTimerRepository(timers: List<TimerModel> = emptyList(), presets: List<TimerPreset> = emptyList()) : TimerRepository {
    val timersState = MutableStateFlow(timers)
    val presetsState = MutableStateFlow(presets)
    private var nextId = (timers.maxOfOrNull { it.id } ?: 0L) + 1

    override fun observeTimers(): Flow<List<TimerModel>> = timersState
    override suspend fun getTimer(id: Long): TimerModel? = timersState.value.firstOrNull { it.id == id }

    override suspend fun upsert(timer: TimerModel): Long {
        val id = if (timer.id > 0) timer.id else nextId++
        if (id >= nextId) nextId = id + 1
        timersState.update { list -> if (list.any { it.id == id }) list.map { if (it.id == id) timer.copy(id = id) else it } else list + timer.copy(id = id) }
        return id
    }

    override suspend fun delete(id: Long) = timersState.update { list -> list.filter { it.id != id } }
    override fun observePresets(): Flow<List<TimerPreset>> = presetsState
    override suspend fun upsertPreset(preset: TimerPreset): Long {
        presetsState.update { it + preset }
        return preset.id
    }
    override suspend fun deletePreset(id: Long) = presetsState.update { list -> list.filter { it.id != id } }
}

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> get() = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) = state.update(transform)
}

/**
 * An [AlarmEngine] that records every call. Occurrences come from the pure schedule calculator
 * (with skips and groups), so skip/dismiss behave like the real engine for these tests.
 */
class FakeAlarmEngine(
    private val repository: FakeAlarmRepository? = null,
    private val clock: TestClock = TestClock(),
    private val timerRepository: FakeTimerRepository? = null,
) : AlarmEngine {
    val ring = MutableStateFlow<ActiveRing?>(null)
    val next = MutableStateFlow<NextAlarm?>(null)
    override val activeRing: StateFlow<ActiveRing?> get() = ring
    override val nextAlarm: StateFlow<NextAlarm?> get() = next

    val calls = mutableListOf<String>()
    var snoozeAllowed = true

    /** Rings the engine holds besides [ring] (snoozed ones), as [ring] (by id) sees them. */
    val parked = mutableMapOf<String, ActiveRing>()

    /** Set to make another ring the current one once a snooze parks the ringing one. */
    var nextRingAfterSnooze: ActiveRing? = null

    override fun ring(ringId: String): ActiveRing? = ring.value?.takeIf { it.ringId == ringId } ?: parked[ringId]

    override suspend fun rescheduleAll(reason: String) {
        calls += "reschedule"
    }

    override suspend fun nextOccurrenceOf(alarmId: Long): Long? {
        val repo = repository ?: return null
        val alarm = repo.getAlarm(alarmId) ?: return null
        val groupEnabled = alarm.groupId?.let { id -> repo.groupsState.value.firstOrNull { it.id == id }?.enabled } ?: true
        return AlarmScheduleCalculator.nextOccurrence(alarm, Instant.ofEpochMilli(clock.now).atZone(clock.zone), groupEnabled = groupEnabled)
            ?.toInstant()?.toEpochMilli()
    }

    override suspend fun skipNext(alarmId: Long) {
        calls += "skip:$alarmId"
        val repo = repository ?: return
        val alarm = repo.getAlarm(alarmId) ?: return
        val occurrence = AlarmScheduleCalculator.nextOccurrence(alarm.copy(skippedOccurrenceAt = null), Instant.ofEpochMilli(clock.now).atZone(clock.zone))
            ?.toInstant()?.toEpochMilli() ?: return
        repo.update(alarmId) { it.copy(skippedOccurrenceAt = occurrence) }
    }

    override suspend fun clearSkip(alarmId: Long) {
        calls += "clearSkip:$alarmId"
        repository?.update(alarmId) { it.copy(skippedOccurrenceAt = null) }
    }

    override suspend fun dismissUpcoming(alarmId: Long) {
        calls += "dismissUpcoming:$alarmId"
        val repo = repository ?: return
        val alarm = repo.getAlarm(alarmId) ?: return
        val occurrence = nextOccurrenceOf(alarmId) ?: return
        repo.update(alarmId) {
            if (it.repeat.isRepeating) it.copy(skippedOccurrenceAt = occurrence) else it.copy(enabled = false, skippedOccurrenceAt = null)
        }
        check(alarm.id == alarmId)
    }

    override suspend fun startNap(minutes: Int, template: Alarm?): Long {
        calls += "nap:$minutes"
        return clock.now + minutes * 60_000L
    }

    override suspend fun testRing(alarm: Alarm, delaySeconds: Int) = Unit

    override suspend fun snooze(ringId: String): Boolean {
        calls += "snooze:$ringId"
        return park(ringId, OWN_SNOOZE_MINUTES)
    }

    override suspend fun snooze(ringId: String, minutes: Int): Boolean {
        calls += "snooze:$ringId:$minutes"
        return park(ringId, minutes.coerceIn(1, 60))
    }

    private fun park(ringId: String, minutes: Int): Boolean {
        if (!snoozeAllowed) return false
        ring.update { it?.copy(state = RingState.SNOOZED, snoozedUntil = clock.now + minutes * 60_000L) }
        nextRingAfterSnooze?.let { next ->
            ring.value?.takeIf { it.ringId == ringId }?.let { parked[ringId] = it }
            ring.value = next
        }
        return true
    }

    override suspend fun dismiss(ringId: String, outcome: RingOutcome) {
        calls += "dismiss:$ringId"
        ring.value = null
    }

    override suspend fun startMission(ringId: String) = Unit
    override fun onMissionInteraction(ringId: String) = Unit
    override suspend fun completeMission(ringId: String) = Unit
    override suspend fun abandonMission(ringId: String) = Unit
    override suspend fun confirmAwake(ringId: String) = Unit

    override suspend fun scheduleTimer(timerId: Long, endAt: Long) {
        calls += "scheduleTimer:$timerId@$endAt"
    }

    override suspend fun cancelTimer(timerId: Long) {
        calls += "cancelTimer:$timerId"
    }

    override suspend fun triggerNow(kind: RingKind, sourceId: Long, alarm: Alarm) = Unit
    override suspend fun integrityReport(repair: Boolean): IntegrityReport = IntegrityReport(0, 0, emptyList(), false, true, 0L)

    companion object {
        /** The snooze length of the alarms in these tests (what [snooze] without minutes uses). */
        const val OWN_SNOOZE_MINUTES = 5
    }
}

/** A complete [AppGraph]: alarms, timers, settings and the engine are fakes, the rest is inert. */
class FakeAppGraph(
    val clock: TestClock = TestClock(),
    override val alarms: FakeAlarmRepository = FakeAlarmRepository(),
    override val timers: FakeTimerRepository = FakeTimerRepository(),
    override val settings: FakeSettingsRepository = FakeSettingsRepository(),
    override val engine: FakeAlarmEngine = FakeAlarmEngine(alarms, clock, timers),
) : AppGraph {
    override val buildInfo = BuildInfo("io.github.tweeter042.alarmclock", "1.0.0", 1, "2026-11-29T09:00:00+07:00", "", isDebug = true)

    /** Unconfined: work launched by receivers finishes before onReceive returns. */
    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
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
    override val weather: WeatherProvider = object : WeatherProvider {
        override val latest: Flow<WeatherSnapshot?> = flowOf(null)
        override suspend fun refresh(force: Boolean): Result<WeatherSnapshot> = Result.failure(UnsupportedOperationException())
        override suspend fun cached(maxAgeMinutes: Int): WeatherSnapshot? = null
        override suspend fun conditionAt(atMillis: Long): Result<WeatherCondition> = Result.failure(UnsupportedOperationException())
        override suspend fun searchPlaces(query: String, languageTag: String): Result<List<PlaceResult>> = Result.success(emptyList())
    }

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
    override val events: EventLogRepository = object : EventLogRepository {
        override suspend fun insert(event: AlarmEvent): Long = 0L
        override suspend fun update(event: AlarmEvent) = Unit
        override fun observeBetween(fromMillis: Long, toMillis: Long): Flow<List<AlarmEvent>> = flowOf(emptyList())
        override suspend fun between(fromMillis: Long, toMillis: Long): List<AlarmEvent> = emptyList()
        override suspend fun insertSleepLog(log: SleepLog): Long = 0L
        override fun observeSleepLogs(fromMillis: Long, toMillis: Long): Flow<List<SleepLog>> = flowOf(emptyList())
        override suspend fun prune(beforeMillis: Long) = Unit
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
    override val smartHome: SmartHomeController = object : SmartHomeController {
        override val isConfigured: Flow<Boolean> = flowOf(false)
        override suspend fun testConnection(): Result<Unit> = Result.failure(UnsupportedOperationException())
        override suspend fun devices(): Result<List<SmartDevice>> = Result.success(emptyList())
        override suspend fun scenes(): Result<List<SmartScene>> = Result.success(emptyList())
        override suspend fun runScene(sceneId: String): Result<Unit> = Result.failure(UnsupportedOperationException())
        override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())
        override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = Result.failure(UnsupportedOperationException())
        override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.failure(UnsupportedOperationException())
    }
    override val wear: WearBridge = object : WearBridge {
        override val nodes: Flow<List<WearNode>> = flowOf(emptyList())
        override suspend fun refreshNodes(): List<WearNode> = emptyList()
        override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) = Unit
        override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) = Unit
        override suspend fun ringStarted(ring: ActiveRing) = Unit
        override suspend fun ringSnoozed(ringId: String, until: Long) = Unit
        override suspend fun ringStopped(ringId: String, outcome: RingOutcome) = Unit
        override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) = Unit
    }
    override val health: HealthSleepSource = object : HealthSleepSource {
        override fun availability(): HealthAvailability = HealthAvailability.NOT_SUPPORTED
        override suspend fun hasPermissions(): Boolean = false
        override suspend fun sleepSessions(fromMillis: Long, toMillis: Long): Result<List<SleepSessionInfo>> = Result.success(emptyList())
    }
    override val music: MusicLauncher = object : MusicLauncher {
        override fun installedTargets(): List<OpenAppTarget> = emptyList()
        override fun launch(context: Context, target: OpenAppTarget): Boolean = false
        override suspend fun startSpotifyPlayback(uri: String): Boolean = false
        override fun stopSpotifyPlayback() = Unit
    }
}

/** Robolectric application that serves a swappable [FakeAppGraph] (receivers, tiles and widgets reach it via appGraph()). */
class TestWidgetsApplication : Application(), AppGraphProvider {
    var graph: AppGraph = FakeAppGraph()
    override val appGraph: AppGraph get() = graph
}
