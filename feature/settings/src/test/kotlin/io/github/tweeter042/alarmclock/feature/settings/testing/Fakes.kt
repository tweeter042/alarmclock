package io.github.tweeter042.alarmclock.feature.settings.testing

import android.content.Context
import android.content.Intent
import io.github.tweeter042.alarmclock.core.model.AppGraph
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
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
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
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.feature.settings.backup.BackupStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    var updates = 0
        private set
    override val settings: Flow<AppSettings> get() = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        updates++
        state.update(transform)
    }
}

/** A health checker that returns [items]; manual confirmations are recorded and reflected. */
class FakeReliabilityChecker(
    var items: List<HealthItem> = SampleHealth.mixed,
    var samsung: Boolean = true,
    var failNext: Boolean = false,
) : ReliabilityChecker {
    var checks = 0
        private set
    val confirmations = mutableListOf<Pair<HealthItemId, Boolean>>()
    val fixRequests = mutableListOf<HealthItemId>()

    override suspend fun check(): List<HealthItem> {
        checks++
        if (failNext) {
            failNext = false
            error("check failed")
        }
        return items
    }

    override fun fixIntents(context: Context, id: HealthItemId): List<Intent> {
        fixRequests += id
        return listOf(Intent("test.fix.${id.name}"))
    }

    override suspend fun setManualConfirmed(id: HealthItemId, confirmed: Boolean) {
        confirmations += id to confirmed
        items = items.map { if (it.id == id) it.copy(status = if (confirmed) HealthStatus.MANUAL_CONFIRMED else HealthStatus.MANUAL_UNCONFIRMED) else it }
    }

    override fun isSamsungDevice(): Boolean = samsung
}

/** An [AlarmEngine] that records test rings and integrity checks; [ring] drives `activeRing`. */
class FakeAlarmEngine : AlarmEngine {
    val ring = MutableStateFlow<ActiveRing?>(null)
    override val activeRing: StateFlow<ActiveRing?> get() = ring
    override val nextAlarm: StateFlow<NextAlarm?> = MutableStateFlow(null)
    val testRings = mutableListOf<Pair<Alarm, Int>>()
    var failTestRing = false
    val integrityCalls = mutableListOf<Boolean>()
    var report = IntegrityReport(expected = 4, registered = 4, missingSourceIds = emptyList(), repaired = false, systemNextAlarmMatches = true, checkedAt = 0L)

    override suspend fun rescheduleAll(reason: String) = Unit
    override suspend fun nextOccurrenceOf(alarmId: Long): Long? = null
    override suspend fun skipNext(alarmId: Long) = Unit
    override suspend fun clearSkip(alarmId: Long) = Unit
    override suspend fun dismissUpcoming(alarmId: Long) = Unit
    override suspend fun startNap(minutes: Int, template: Alarm?): Long = 0L
    override suspend fun testRing(alarm: Alarm, delaySeconds: Int) {
        if (failTestRing) error("engine unavailable")
        testRings += alarm to delaySeconds
    }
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
    override suspend fun integrityReport(repair: Boolean): IntegrityReport {
        integrityCalls += repair
        return report
    }
}

/** A backup manager that writes/reads a marker and returns [summary], or fails with [failure]. */
class FakeBackupManager(
    var summary: BackupSummary = SampleBackup.summary,
    var failure: Throwable? = null,
) : BackupManager {
    val exported = mutableListOf<String>()
    val imported = mutableListOf<Pair<String, Boolean>>()
    var autoBackups = 0
        private set

    override suspend fun exportTo(out: OutputStream): Result<BackupSummary> {
        failure?.let { return Result.failure(it) }
        out.write(MARKER.toByteArray())
        exported += MARKER
        return Result.success(summary)
    }

    override suspend fun importFrom(input: InputStream, replace: Boolean): Result<BackupSummary> {
        failure?.let { return Result.failure(it) }
        imported += input.readBytes().decodeToString() to replace
        return Result.success(summary)
    }

    override suspend fun autoBackupNow(): Result<String> {
        failure?.let { return Result.failure(it) }
        autoBackups++
        return Result.success("content://backups/$autoBackups")
    }

    companion object {
        const val MARKER = "{\"format\":\"alarmclock-backup\"}"
    }
}

/** A failure with its own message, like core:data's BackupException. */
class FakeLocalizedError(override val messageRes: Int) : IOException("localized"), LocalizedError

/** In-memory documents and folder permissions. */
class FakeBackupStorage : BackupStorage {
    val documents = mutableMapOf<String, ByteArrayOutputStream>()
    val inputs = mutableMapOf<String, String>()
    val takenFolders = mutableListOf<String>()
    val releasedFolders = mutableListOf<String>()
    val schedules = mutableListOf<BackupSettings>()
    var canKeepFolders = true
    var writable = true
    var names = mutableMapOf<String, String>()

    override fun takeFolder(treeUri: String): Boolean {
        if (canKeepFolders) takenFolders += treeUri
        return canKeepFolders
    }

    override fun releaseFolder(treeUri: String) {
        releasedFolders += treeUri
    }

    override fun canWrite(treeUri: String): Boolean = writable && treeUri in takenFolders + names.keys
    override fun folderName(treeUri: String): String? = names[treeUri]
    override fun openOutput(uri: String): OutputStream? = ByteArrayOutputStream().also { documents[uri] = it }
    override fun openInput(uri: String): InputStream? = inputs[uri]?.let { ByteArrayInputStream(it.toByteArray()) }
    override fun syncSchedule(settings: BackupSettings) {
        schedules += settings
    }
}

class FakeRoutineRepository(items: List<MorningRoutineItem> = emptyList()) : RoutineRepository {
    val state = MutableStateFlow(items)
    private var nextId = (items.maxOfOrNull { it.id } ?: 0L) + 1
    override fun observeItems(): Flow<List<MorningRoutineItem>> = state.map { list -> list.sortedWith(compareBy({ it.sortOrder }, { it.id })) }
    override suspend fun upsert(item: MorningRoutineItem): Long {
        val id = if (item.id > 0) item.id else nextId++
        state.update { list -> list.filter { it.id != id } + item.copy(id = id) }
        return id
    }
    override suspend fun delete(id: Long) = state.update { list -> list.filter { it.id != id } }
    override suspend fun reorder(ids: List<Long>) = state.update { list ->
        list.map { item -> item.copy(sortOrder = ids.indexOf(item.id).let { if (it < 0) Int.MAX_VALUE else it }) }
    }
}

class FakeAppIcons(var currentIcon: AppIconVariant = AppIconVariant.DEFAULT) : AppIconController {
    val changes = mutableListOf<AppIconVariant>()
    override val available: List<AppIconVariant> = AppIconVariant.entries
    override fun current(): AppIconVariant = currentIcon
    override fun set(variant: AppIconVariant) {
        changes += variant
        currentIcon = variant
    }
}

class FakeChangelog(private val list: List<ChangelogEntry> = SampleChangelog.entries) : ChangelogRepository {
    override suspend fun entries(): List<ChangelogEntry> = list
    override suspend fun entryFor(versionCode: Int): ChangelogEntry? = list.firstOrNull { it.versionCode == versionCode }
}

class FakeNewsProvider(var result: Result<List<NewsHeadline>> = Result.success(emptyList())) : NewsProvider {
    var calls = 0
        private set
    override suspend fun headlines(limit: Int): Result<List<NewsHeadline>> {
        calls++
        return result.map { it.take(limit) }
    }
}

/** Alarms kept in memory; [updates] counts the writes. */
class FakeAlarmRepository(initial: List<Alarm> = emptyList()) : AlarmRepository {
    val state = MutableStateFlow(initial)
    var updates = 0
        private set
    override fun observeAlarms(): Flow<List<Alarm>> = state
    override fun observeAlarm(id: Long): Flow<Alarm?> = state.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getAlarm(id: Long): Alarm? = state.value.firstOrNull { it.id == id }
    override suspend fun getAlarms(): List<Alarm> = state.value
    override suspend fun upsert(alarm: Alarm): Long {
        updates++
        val id = if (alarm.id == 0L) (state.value.maxOfOrNull { it.id } ?: 0L) + 1 else alarm.id
        state.update { list -> list.filterNot { it.id == id } + alarm.copy(id = id) }
        return id
    }
    override suspend fun delete(id: Long) = state.update { list -> list.filterNot { it.id == id } }
    override suspend fun setEnabled(id: Long, enabled: Boolean) = update(id) { it.copy(enabled = enabled) }
    override suspend fun update(id: Long, transform: (Alarm) -> Alarm) {
        updates++
        state.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }
    override fun observeGroups(): Flow<List<AlarmGroup>> = flowOf(emptyList())
    override suspend fun getGroups(): List<AlarmGroup> = emptyList()
    override suspend fun upsertGroup(group: AlarmGroup): Long = 0L
    override suspend fun deleteGroup(id: Long) = Unit
    override suspend fun setGroupEnabled(id: Long, enabled: Boolean) = Unit
}

/** Calendar alarm rules kept in memory. */
class FakeCalendarRuleRepository(initial: List<CalendarAlarmRule> = emptyList()) : CalendarRuleRepository {
    val state = MutableStateFlow(initial)
    override fun observe(): Flow<List<CalendarAlarmRule>> = state
    override suspend fun getAll(): List<CalendarAlarmRule> = state.value
    override suspend fun get(id: Long): CalendarAlarmRule? = state.value.firstOrNull { it.id == id }
    override suspend fun upsert(rule: CalendarAlarmRule): Long {
        state.update { list -> list.filterNot { it.id == rule.id } + rule }
        return rule.id
    }
    override suspend fun delete(id: Long) = state.update { list -> list.filterNot { it.id == id } }
}

/** Location alarms kept in memory. */
class FakeLocationAlarmRepository(initial: List<LocationAlarm> = emptyList()) : LocationAlarmRepository {
    val state = MutableStateFlow(initial)
    override fun observe(): Flow<List<LocationAlarm>> = state
    override suspend fun getAll(): List<LocationAlarm> = state.value
    override suspend fun get(id: Long): LocationAlarm? = state.value.firstOrNull { it.id == id }
    override suspend fun upsert(alarm: LocationAlarm): Long {
        state.update { list -> list.filterNot { it.id == alarm.id } + alarm }
        return alarm.id
    }
    override suspend fun delete(id: Long) = state.update { list -> list.filterNot { it.id == id } }
}

/** SmartThings whose [connection] the test sets (not set up by default). */
class FakeSmartHome(initial: SmartHomeConnection = SmartHomeConnection.NOT_SET_UP) : SmartHomeController {
    override val connection = MutableStateFlow(initial)
    override val isConfigured: Flow<Boolean> = connection.map { it == SmartHomeConnection.CONNECTED || it == SmartHomeConnection.SIGN_IN_AGAIN }
    override suspend fun testConnection(): Result<Unit> = Result.failure(UnsupportedOperationException())
    override suspend fun devices(): Result<List<SmartDevice>> = Result.success(emptyList())
    override suspend fun scenes(): Result<List<SmartScene>> = Result.success(emptyList())
    override suspend fun runScene(sceneId: String): Result<Unit> = Result.failure(UnsupportedOperationException())
    override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())
    override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = Result.failure(UnsupportedOperationException())
    override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.failure(UnsupportedOperationException())
}

/** A complete [AppGraph] for Compose tests and screenshots. */
class FakeAppGraph(
    override val settings: FakeSettingsRepository = FakeSettingsRepository(),
    override val reliability: FakeReliabilityChecker = FakeReliabilityChecker(),
    override val engine: FakeAlarmEngine = FakeAlarmEngine(),
    override val backup: FakeBackupManager = FakeBackupManager(),
    override val routine: FakeRoutineRepository = FakeRoutineRepository(),
    override val appIcons: FakeAppIcons = FakeAppIcons(),
    override val changelog: ChangelogRepository = FakeChangelog(),
    override val news: NewsProvider = FakeNewsProvider(),
    override val alarms: FakeAlarmRepository = FakeAlarmRepository(),
    override val calendarRules: FakeCalendarRuleRepository = FakeCalendarRuleRepository(),
    override val locationAlarms: FakeLocationAlarmRepository = FakeLocationAlarmRepository(),
    override val smartHome: FakeSmartHome = FakeSmartHome(),
) : AppGraph {
    override val buildInfo = SampleBuild.info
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
    override val events: EventLogRepository = object : EventLogRepository {
        override suspend fun insert(event: AlarmEvent): Long = 0L
        override suspend fun update(event: AlarmEvent) = Unit
        override fun observeBetween(fromMillis: Long, toMillis: Long): Flow<List<AlarmEvent>> = flowOf(emptyList())
        override suspend fun between(fromMillis: Long, toMillis: Long): List<AlarmEvent> = emptyList()
        override suspend fun insertSleepLog(log: SleepLog): Long = 0L
        override fun observeSleepLogs(fromMillis: Long, toMillis: Long): Flow<List<SleepLog>> = flowOf(emptyList())
        override suspend fun prune(beforeMillis: Long) = Unit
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
    override val weather: WeatherProvider = object : WeatherProvider {
        override val latest: Flow<WeatherSnapshot?> = flowOf(null)
        override suspend fun refresh(force: Boolean): Result<WeatherSnapshot> = Result.failure(UnsupportedOperationException())
        override suspend fun cached(maxAgeMinutes: Int): WeatherSnapshot? = null
        override suspend fun conditionAt(atMillis: Long): Result<WeatherCondition> = Result.failure(UnsupportedOperationException())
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
