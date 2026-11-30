package io.github.tweeter042.alarmclock

import android.app.Application
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.AppGraphProvider
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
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
import io.github.tweeter042.alarmclock.core.model.service.ChangelogEntry
import io.github.tweeter042.alarmclock.core.model.service.ChangelogRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.LocalizedText
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.stub.FakeAppIconController
import io.github.tweeter042.alarmclock.stub.InertBackupManager
import io.github.tweeter042.alarmclock.stub.InertCalendarRuleRepository
import io.github.tweeter042.alarmclock.stub.InertEventLogRepository
import io.github.tweeter042.alarmclock.stub.InertHolidayRepository
import io.github.tweeter042.alarmclock.stub.InertLocationAlarmRepository
import io.github.tweeter042.alarmclock.stub.InertMissionAssetRepository
import io.github.tweeter042.alarmclock.stub.InertRoutineRepository
import io.github.tweeter042.alarmclock.stub.MemorySecretStore
import io.github.tweeter042.alarmclock.stub.NoOpAlarmEngine
import io.github.tweeter042.alarmclock.stub.NoOpBriefingComposer
import io.github.tweeter042.alarmclock.stub.NoOpCalendarSource
import io.github.tweeter042.alarmclock.stub.NoOpHealthSleepSource
import io.github.tweeter042.alarmclock.stub.NoOpHolidayProvider
import io.github.tweeter042.alarmclock.stub.NoOpMusicLauncher
import io.github.tweeter042.alarmclock.stub.NoOpNewsProvider
import io.github.tweeter042.alarmclock.stub.NoOpQuoteProvider
import io.github.tweeter042.alarmclock.stub.NoOpReliabilityChecker
import io.github.tweeter042.alarmclock.stub.NoOpSmartHomeController
import io.github.tweeter042.alarmclock.stub.NoOpSpeaker
import io.github.tweeter042.alarmclock.stub.NoOpWearBridge
import io.github.tweeter042.alarmclock.stub.NoOpWeatherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Application for shell tests: the graph is swapped per test (no disk, no shared state). */
class TestApplication : Application(), AppGraphProvider {
    var graph: AppGraph = TestAppGraph()
    override val appGraph: AppGraph get() = graph
}

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> get() = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) = state.update(transform)
}

class FakeChangelog(private val entries: List<ChangelogEntry> = emptyList()) : ChangelogRepository {
    override suspend fun entries(): List<ChangelogEntry> = entries.sortedByDescending { it.versionCode }
    override suspend fun entryFor(versionCode: Int): ChangelogEntry? = entries.firstOrNull { it.versionCode == versionCode }
}

/** In-memory alarms and groups: the real alarm list and editor (:feature:alarms) run on it. */
class FakeAlarmRepository : AlarmRepository {
    val alarmsState = MutableStateFlow<List<Alarm>>(emptyList())
    val groupsState = MutableStateFlow<List<AlarmGroup>>(emptyList())
    private var nextId = 1L

    override fun observeAlarms(): Flow<List<Alarm>> = alarmsState
    override fun observeAlarm(id: Long): Flow<Alarm?> = alarmsState.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getAlarm(id: Long): Alarm? = alarmsState.value.firstOrNull { it.id == id }
    override suspend fun getAlarms(): List<Alarm> = alarmsState.value

    override suspend fun upsert(alarm: Alarm): Long {
        val id = if (alarm.id > 0) alarm.id else nextId++
        alarmsState.update { list -> list.filter { it.id != id } + alarm.copy(id = id) }
        return id
    }

    override suspend fun delete(id: Long) = alarmsState.update { list -> list.filter { it.id != id } }
    override suspend fun setEnabled(id: Long, enabled: Boolean) = update(id) { it.copy(enabled = enabled) }
    override suspend fun update(id: Long, transform: (Alarm) -> Alarm) =
        alarmsState.update { list -> list.map { if (it.id == id) transform(it).copy(id = id) else it } }

    override fun observeGroups(): Flow<List<AlarmGroup>> = groupsState
    override suspend fun getGroups(): List<AlarmGroup> = groupsState.value

    override suspend fun upsertGroup(group: AlarmGroup): Long {
        val id = if (group.id > 0) group.id else nextId++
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

/** No timers or presets and writes are dropped: the Timer tab opens on its empty keypad. */
class InertTimerRepository : TimerRepository {
    override fun observeTimers(): Flow<List<TimerModel>> = flowOf(emptyList())
    override suspend fun getTimer(id: Long): TimerModel? = null
    override suspend fun upsert(timer: TimerModel): Long = 0L
    override suspend fun delete(id: Long) = Unit
    override fun observePresets(): Flow<List<TimerPreset>> = flowOf(emptyList())
    override suspend fun upsertPreset(preset: TimerPreset): Long = 0L
    override suspend fun deletePreset(id: Long) = Unit
}

/** A stopwatch that stays reset; writes are dropped. */
class InertStopwatchRepository : StopwatchRepository {
    override val state: Flow<StopwatchState> = flowOf(StopwatchState())
    override suspend fun current(): StopwatchState = StopwatchState()
    override suspend fun update(transform: (StopwatchState) -> StopwatchState) = Unit
}

/** No saved cities; writes are dropped. */
class InertWorldClockRepository : WorldClockRepository {
    override fun observe(): Flow<List<WorldClock>> = flowOf(emptyList())
    override suspend fun upsert(clock: WorldClock): Long = 0L
    override suspend fun delete(id: Long) = Unit
    override suspend fun reorder(ids: List<Long>) = Unit
}

fun changelogEntry(versionCode: Int, versionName: String, vararg highlights: Pair<String, String>) = ChangelogEntry(
    versionName = versionName,
    versionCode = versionCode,
    date = "2026-12-15",
    highlights = highlights.map { (en, th) -> LocalizedText(en, th) },
)

/**
 * An [AppGraph] with in-memory settings, alarms, secrets, launcher icon and changelog, inert
 * repositories (empty, writes dropped), the NoOp stand-ins of the engine, integrations and
 * connected devices, and nothing on disk. No member throws: every screen the shell reaches opens.
 */
class TestAppGraph(
    override val settings: FakeSettingsRepository = FakeSettingsRepository(),
    override val changelog: ChangelogRepository = FakeChangelog(),
    versionCode: Int = 1,
    versionName: String = "1.0.0",
    aiModelName: String = "",
    appIcons: AppIconController? = null,
    override val engine: AlarmEngine = NoOpAlarmEngine(),
) : AppGraph {
    override val buildInfo = BuildInfo(
        applicationId = "io.github.tweeter042.alarmclock",
        versionName = versionName,
        versionCode = versionCode,
        buildDate = "2026-12-15T09:00:00+07:00",
        aiModelName = aiModelName,
        isDebug = true,
    )

    /** Unconfined: work launched by the UI (e.g. storing the seen version) finishes immediately. */
    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    override val appIcons: AppIconController = appIcons ?: FakeAppIconController()
    override val alarms: AlarmRepository = FakeAlarmRepository()
    override val reliability: ReliabilityChecker = NoOpReliabilityChecker()
    override val weather: WeatherProvider = NoOpWeatherProvider()
    override val holidayProvider: HolidayProvider = NoOpHolidayProvider()
    override val calendar: CalendarSource = NoOpCalendarSource()
    override val speaker: Speaker = NoOpSpeaker()
    override val briefing: BriefingComposer = NoOpBriefingComposer()
    override val quotes: QuoteProvider = NoOpQuoteProvider()
    override val news: NewsProvider = NoOpNewsProvider()
    override val smartHome: SmartHomeController = NoOpSmartHomeController()
    override val wear: WearBridge = NoOpWearBridge()
    override val health: HealthSleepSource = NoOpHealthSleepSource()
    override val music: MusicLauncher = NoOpMusicLauncher()

    override val timers: TimerRepository = InertTimerRepository()
    override val stopwatch: StopwatchRepository = InertStopwatchRepository()
    override val worldClocks: WorldClockRepository = InertWorldClockRepository()

    override val secrets: SecretStore = MemorySecretStore()
    override val holidays: HolidayRepository = InertHolidayRepository()
    override val events: EventLogRepository = InertEventLogRepository()
    override val routine: RoutineRepository = InertRoutineRepository()
    override val missionAssets: MissionAssetRepository = InertMissionAssetRepository()
    override val calendarRules: CalendarRuleRepository = InertCalendarRuleRepository()
    override val locationAlarms: LocationAlarmRepository = InertLocationAlarmRepository()
    override val backup: BackupManager = InertBackupManager()
}
