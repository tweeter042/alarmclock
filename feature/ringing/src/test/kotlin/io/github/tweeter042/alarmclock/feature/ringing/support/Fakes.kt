package io.github.tweeter042.alarmclock.feature.ringing.support

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.MorningRoutineItem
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
import io.github.tweeter042.alarmclock.core.model.service.Briefing
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.BuildInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.ChangelogRepository
import io.github.tweeter042.alarmclock.core.model.service.HealthSleepSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.AppIconController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/**
 * An [AlarmEngine] that records the ring screen's calls and applies them to [ring] roughly like
 * the real state machine (enough for the screen's flows). [snoozeAccepted] = null follows
 * SnoozePolicy (MISSION_TO_SNOOZE refuses).
 */
class FakeAlarmEngine(initial: ActiveRing? = null) : AlarmEngine {
    val ring = MutableStateFlow(initial)
    override val activeRing: StateFlow<ActiveRing?> get() = ring
    override val nextAlarm: StateFlow<NextAlarm?> = MutableStateFlow(null)

    val calls = mutableListOf<String>()
    var snoozeAccepted: Boolean? = null
    /** Applies the calls to [ring] (false: only records them). */
    var simulate = true
    var failNext: Throwable? = null
    var now: Long = Samples.NOW

    private fun record(call: String) {
        calls += call
        failNext?.let {
            failNext = null
            throw it
        }
    }

    override suspend fun snooze(ringId: String): Boolean {
        record("snooze:$ringId")
        val current = ring.value?.takeIf { it.ringId == ringId } ?: return false
        if (current.kind == RingKind.TIMER) {
            if (simulate) ring.value = null
            return true
        }
        val accepted = snoozeAccepted ?: (SnoozePolicy.canSnooze(current.alarm.snooze, current.snoozeCount) &&
            !SnoozePolicy.missionsRequiredToSnooze(current.alarm))
        if (accepted && simulate) applySnooze(current)
        if (!accepted && SnoozePolicy.missionsRequiredToSnooze(current.alarm) && SnoozePolicy.canSnooze(current.alarm.snooze, current.snoozeCount)) {
            pendingSnooze += ringId
        }
        return accepted
    }

    /** Rings whose missions snooze instead of dismissing (MISSION_TO_SNOOZE). */
    val pendingSnooze = mutableSetOf<String>()

    private fun applySnooze(current: ActiveRing) {
        val minutes = SnoozePolicy.nextDurationMinutes(current.alarm.snooze, current.snoozeCount)
        ring.value = current.copy(
            state = RingState.SNOOZED,
            snoozeCount = current.snoozeCount + 1,
            snoozedUntil = now + minutes * 60_000L,
            currentMissionIndex = 0,
        )
    }

    override suspend fun dismiss(ringId: String, outcome: RingOutcome) {
        record("dismiss:$ringId")
        val current = ring.value?.takeIf { it.ringId == ringId } ?: return
        if (simulate) applyDismiss(current)
    }

    /** What a dismissal leaves behind: the awake check if enabled, otherwise nothing (or [queued]). */
    private fun applyDismiss(current: ActiveRing) {
        ring.value = if (current.alarm.awakeCheck.enabled && current.kind != RingKind.TIMER && current.state != RingState.AWAKE_CHECK) {
            current.copy(state = RingState.AWAKE_CHECK, awakeCheckDueAt = now + current.alarm.awakeCheck.delayMinutes * 60_000L, awakePromptShowing = false)
        } else {
            queued
        }
        queued = null
    }

    /** The ring the engine makes current after the next dismissal. */
    var queued: ActiveRing? = null

    override suspend fun startMission(ringId: String) {
        record("startMission:$ringId")
        if (simulate) ring.update { r -> r?.takeIf { it.ringId == ringId }?.copy(state = RingState.MISSION, snoozedUntil = null) ?: r }
    }

    override fun onMissionInteraction(ringId: String) {
        calls += "interaction:$ringId"
    }

    override suspend fun completeMission(ringId: String) {
        record("completeMission:$ringId")
        val current = ring.value?.takeIf { it.ringId == ringId } ?: return
        if (!simulate) return
        val next = current.currentMissionIndex + 1
        if (next >= current.alarm.missions.size) {
            if (pendingSnooze.remove(ringId)) applySnooze(current) else applyDismiss(current)
        } else {
            ring.value = current.copy(currentMissionIndex = next)
        }
    }

    override suspend fun abandonMission(ringId: String) {
        record("abandonMission:$ringId")
        pendingSnooze -= ringId
        if (simulate) {
            ring.update { r ->
                r?.takeIf { it.ringId == ringId && it.state == RingState.MISSION }
                    ?.copy(state = RingState.RINGING, currentMissionIndex = if (r.alarm.dismiss.antiCheat) 0 else r.currentMissionIndex)
                    ?: r
            }
        }
    }

    override suspend fun confirmAwake(ringId: String) {
        record("confirmAwake:$ringId")
        if (simulate) ring.update { r -> if (r?.ringId == ringId) null else r }
    }

    override suspend fun rescheduleAll(reason: String) = Unit
    override suspend fun nextOccurrenceOf(alarmId: Long): Long? = null
    override suspend fun skipNext(alarmId: Long) = Unit
    override suspend fun clearSkip(alarmId: Long) = Unit
    override suspend fun dismissUpcoming(alarmId: Long) = Unit
    override suspend fun startNap(minutes: Int, template: Alarm?): Long = 0L
    override suspend fun testRing(alarm: Alarm, delaySeconds: Int) = Unit
    override suspend fun scheduleTimer(timerId: Long, endAt: Long) = Unit
    override suspend fun cancelTimer(timerId: Long) = Unit
    override suspend fun triggerNow(kind: RingKind, sourceId: Long, alarm: Alarm) = Unit
    override suspend fun integrityReport(repair: Boolean): IntegrityReport = IntegrityReport(0, 0, emptyList(), false, true, 0L)
}

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> get() = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) = state.update(transform)
}

class FakeWeatherProvider(var snapshot: WeatherSnapshot? = Samples.weather, var hang: Boolean = false) : WeatherProvider {
    override val latest: Flow<WeatherSnapshot?> get() = MutableStateFlow(snapshot)
    override suspend fun refresh(force: Boolean): Result<WeatherSnapshot> = snapshot?.let { Result.success(it) } ?: Result.failure(IllegalStateException())
    override suspend fun cached(maxAgeMinutes: Int): WeatherSnapshot? {
        if (hang) awaitCancellation()
        return snapshot
    }
    override suspend fun conditionAt(atMillis: Long): Result<WeatherCondition> = Result.success(WeatherCondition.CLEAR)
    override suspend fun searchPlaces(query: String, languageTag: String): Result<List<PlaceResult>> = Result.success(emptyList())
}

class FakeBriefingComposer(var briefing: Briefing? = Samples.briefing, var hang: Boolean = false, var error: Throwable? = null) : BriefingComposer {
    val requests = mutableListOf<Pair<Alarm, String>>()
    override suspend fun compose(alarm: Alarm, atMillis: Long, languageTag: String): Briefing {
        requests += alarm to languageTag
        error?.let { throw it }
        if (hang) awaitCancellation()
        return briefing ?: error("no briefing")
    }
}

class FakeQuoteProvider(var quote: Quote = Samples.quote) : QuoteProvider {
    override fun quoteOfTheDay(date: LocalDate, languageTag: String): Quote = quote
}

class FakeRoutineRepository(items: List<MorningRoutineItem> = Samples.routine, private val silent: Boolean = false) : RoutineRepository {
    val items = MutableStateFlow(items)
    override fun observeItems(): Flow<List<MorningRoutineItem>> = if (silent) emptyFlow() else this.items
    override suspend fun upsert(item: MorningRoutineItem): Long = item.id
    override suspend fun delete(id: Long) = Unit
    override suspend fun reorder(ids: List<Long>) = Unit
}

class FakeAlarmRepository(alarms: List<Alarm> = emptyList()) : AlarmRepository {
    val alarms = MutableStateFlow(alarms)
    override fun observeAlarms(): Flow<List<Alarm>> = alarms
    override fun observeAlarm(id: Long): Flow<Alarm?> = alarms.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getAlarm(id: Long): Alarm? = alarms.value.firstOrNull { it.id == id }
    override suspend fun getAlarms(): List<Alarm> = alarms.value
    override suspend fun upsert(alarm: Alarm): Long = alarm.id
    override suspend fun delete(id: Long) = Unit
    override suspend fun setEnabled(id: Long, enabled: Boolean) = Unit
    override suspend fun update(id: Long, transform: (Alarm) -> Alarm) = Unit
    override fun observeGroups(): Flow<List<AlarmGroup>> = MutableStateFlow(emptyList())
    override suspend fun getGroups(): List<AlarmGroup> = emptyList()
    override suspend fun upsertGroup(group: AlarmGroup): Long = group.id
    override suspend fun deleteGroup(id: Long) = Unit
    override suspend fun setGroupEnabled(id: Long, enabled: Boolean) = Unit
}

class FakeMusicLauncher(var result: Boolean = true) : MusicLauncher {
    val launched = mutableListOf<OpenAppTarget>()
    override fun installedTargets(): List<OpenAppTarget> = emptyList()
    override fun launch(context: Context, target: OpenAppTarget): Boolean {
        launched += target
        return result
    }
    override suspend fun startSpotifyPlayback(uri: String): Boolean = false
    override fun stopSpotifyPlayback() = Unit
}

/** The graph the ring module uses; everything else fails loudly. */
class TestAppGraph(
    override val engine: FakeAlarmEngine = FakeAlarmEngine(),
    override val settings: FakeSettingsRepository = FakeSettingsRepository(),
    override val weather: FakeWeatherProvider = FakeWeatherProvider(),
    override val briefing: FakeBriefingComposer = FakeBriefingComposer(),
    override val quotes: FakeQuoteProvider = FakeQuoteProvider(),
    override val routine: FakeRoutineRepository = FakeRoutineRepository(),
    override val alarms: FakeAlarmRepository = FakeAlarmRepository(),
    override val music: FakeMusicLauncher = FakeMusicLauncher(),
    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : AppGraph {
    override val buildInfo = BuildInfo("io.github.tweeter042.alarmclock", "1.0.0", 1, "2026-11-29T09:00:00+07:00", "", true)
    override val secrets: SecretStore get() = unused()
    override val holidays: HolidayRepository get() = unused()
    override val timers: TimerRepository get() = unused()
    override val stopwatch: StopwatchRepository get() = unused()
    override val worldClocks: WorldClockRepository get() = unused()
    override val events: EventLogRepository get() = unused()
    override val missionAssets: MissionAssetRepository get() = unused()
    override val calendarRules: CalendarRuleRepository get() = unused()
    override val locationAlarms: LocationAlarmRepository get() = unused()
    override val backup: BackupManager get() = unused()
    override val changelog: ChangelogRepository get() = unused()
    override val appIcons: AppIconController get() = unused()
    override val reliability: ReliabilityChecker get() = unused()
    override val holidayProvider: HolidayProvider get() = unused()
    override val calendar: CalendarSource get() = unused()
    override val speaker: Speaker get() = unused()
    override val news: NewsProvider get() = unused()
    override val smartHome: SmartHomeController get() = unused()
    override val wear: WearBridge get() = unused()
    override val health: HealthSleepSource get() = unused()

    private fun unused(): Nothing = error("Not used by feature:ringing")
}
