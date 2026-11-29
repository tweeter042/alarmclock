package io.github.tweeter042.alarmclock.feature.integrations.testing

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.WorldClock
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.MissionAssetRepository
import io.github.tweeter042.alarmclock.core.model.repository.RoutineRepository
import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.repository.WorldClockRepository
import io.github.tweeter042.alarmclock.core.model.service.BackupManager
import io.github.tweeter042.alarmclock.core.model.service.BackupSummary
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.BuildInfo
import io.github.tweeter042.alarmclock.core.model.service.ChangelogEntry
import io.github.tweeter042.alarmclock.core.model.service.ChangelogRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthAvailability
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.SleepSessionInfo
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.ProvideAppEnvironment
import io.github.tweeter042.alarmclock.core.ui.time.FixedUiClock
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.io.InputStream
import java.io.OutputStream

/** An [AppGraph] of inert fakes (the screens under test get their state directly). */
class FakeAppGraph(override val settings: FakeSettingsRepository = FakeSettingsRepository()) : AppGraph {
    override val buildInfo = BuildInfo("io.github.tweeter042.alarmclock", "1.0.0", 1, "2026-11-29T07:00:00+07:00", "", isDebug = true)
    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    override val secrets: SecretStore = object : SecretStore {
        override suspend fun get(key: String): String? = null
        override suspend fun put(key: String, value: String?) = Unit
    }
    override val alarms = FakeAlarmRepository()
    override val holidays = FakeHolidayRepository()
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
    override val calendarRules = FakeCalendarRuleRepository()
    override val locationAlarms = FakeLocationAlarmRepository()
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
        override fun current(): AppIconVariant = AppIconVariant.DEFAULT
        override fun set(variant: AppIconVariant) = Unit
    }
    override val engine = FakeAlarmEngine()
    override val reliability: ReliabilityChecker = object : ReliabilityChecker {
        override suspend fun check(): List<HealthItem> = emptyList()
        override fun fixIntents(context: Context, id: HealthItemId) = emptyList<android.content.Intent>()
        override suspend fun setManualConfirmed(id: HealthItemId, confirmed: Boolean) = Unit
        override fun isSamsungDevice(): Boolean = true
    }
    override val weather = FakeWeatherProvider()
    override val holidayProvider = io.github.tweeter042.alarmclock.feature.integrations.holiday.DefaultHolidayProvider(
        settings, holidays, FakeCalendarSource(), io.github.tweeter042.alarmclock.feature.integrations.holiday.ThaiHolidayGenerator { it.name to it.name },
    )
    override val calendar = FakeCalendarSource()
    override val speaker: Speaker = object : Speaker {
        override suspend fun speak(text: String, languageTag: String, ratePercent: Int, useAlarmStream: Boolean): Boolean = false
        override fun stop() = Unit
        override suspend fun isLanguageAvailable(languageTag: String): Boolean = false
    }
    override val briefing: BriefingComposer = object : BriefingComposer {
        override suspend fun compose(alarm: Alarm, atMillis: Long, languageTag: String): Briefing = Briefing("", null, emptyList(), null, emptyList())
    }
    override val quotes = FakeQuotes()
    override val news = FakeNews()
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

/** Settings for screenshots: static frames (reduce motion), the given theme and 24-hour time. */
fun sampleSettings(themeId: ThemeId = ThemeId.MINIMAL): AppSettings = AppSettings(
    appearance = AppearanceSettings(themeId = themeId),
    region = RegionSettings(timeFormat = TimeFormatPref.H24),
    accessibility = AccessibilitySettings(reduceMotion = true),
    onboardingCompleted = true,
)

/** The app environment of a screenshot: fake graph, settings, the fixed clock and the theme. */
@Composable
fun ScreenshotHost(settings: AppSettings, dark: Boolean, content: @Composable () -> Unit) {
    val graph = remember { FakeAppGraph(FakeSettingsRepository(settings)) }
    ProvideAppEnvironment(graph, settings) {
        CompositionLocalProvider(LocalUiClock provides FixedUiClock(TestTime.NOW_MILLIS, TestTime.ZONE)) {
            AlarmClockTheme(settings.appearance, settings.accessibility, forceDark = dark, content = content)
        }
    }
}
