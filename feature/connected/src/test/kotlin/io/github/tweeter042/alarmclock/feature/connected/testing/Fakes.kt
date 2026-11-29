package io.github.tweeter042.alarmclock.feature.connected.testing

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.core.model.entity.AlarmEvent
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.util.concurrent.CopyOnWriteArrayList

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) = state.update(transform)
}

class FakeSecretStore(initial: Map<String, String> = emptyMap()) : SecretStore {
    val values = LinkedHashMap(initial)
    override suspend fun get(key: String): String? = synchronized(values) { values[key] }
    override suspend fun put(key: String, value: String?) {
        synchronized(values) { if (value == null) values.remove(key) else values[key] = value }
    }
}

class FakeAlarmRepository(alarms: List<Alarm> = emptyList(), groups: List<AlarmGroup> = emptyList()) : AlarmRepository {
    val alarms = MutableStateFlow(alarms)
    val groups = MutableStateFlow(groups)
    val enabledCalls = mutableListOf<Pair<Long, Boolean>>()

    override fun observeAlarms(): Flow<List<Alarm>> = alarms
    override fun observeAlarm(id: Long): Flow<Alarm?> = alarms.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getAlarm(id: Long): Alarm? = alarms.value.firstOrNull { it.id == id }
    override suspend fun getAlarms(): List<Alarm> = alarms.value
    override suspend fun upsert(alarm: Alarm): Long {
        val id = if (alarm.id == 0L) (alarms.value.maxOfOrNull { it.id } ?: 0L) + 1 else alarm.id
        alarms.update { list -> list.filter { it.id != id } + alarm.copy(id = id) }
        return id
    }
    override suspend fun delete(id: Long) = alarms.update { list -> list.filter { it.id != id } }
    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        enabledCalls += id to enabled
        update(id) { it.copy(enabled = enabled) }
    }
    override suspend fun update(id: Long, transform: (Alarm) -> Alarm) =
        alarms.update { list -> list.map { if (it.id == id) transform(it) else it } }
    override fun observeGroups(): Flow<List<AlarmGroup>> = groups
    override suspend fun getGroups(): List<AlarmGroup> = groups.value
    override suspend fun upsertGroup(group: AlarmGroup): Long = group.id
    override suspend fun deleteGroup(id: Long) = Unit
    override suspend fun setGroupEnabled(id: Long, enabled: Boolean) = Unit
}

class FakeEventLog(events: List<AlarmEvent> = emptyList()) : EventLogRepository {
    val events = MutableStateFlow(events)
    override suspend fun insert(event: AlarmEvent): Long = 0L
    override suspend fun update(event: AlarmEvent) = Unit
    override fun observeBetween(fromMillis: Long, toMillis: Long): Flow<List<AlarmEvent>> = events
    override suspend fun between(fromMillis: Long, toMillis: Long): List<AlarmEvent> = events.value
    override suspend fun insertSleepLog(log: SleepLog): Long = 0L
    override fun observeSleepLogs(fromMillis: Long, toMillis: Long): Flow<List<SleepLog>> = MutableStateFlow(emptyList())
    override suspend fun prune(beforeMillis: Long) = Unit
}

/** Records what the watch handler and the sunrise lights ask of the engine. */
class FakeAlarmEngine(active: ActiveRing? = null) : AlarmEngine {
    sealed interface Call {
        data class Snooze(val ringId: String) : Call
        data class Dismiss(val ringId: String, val outcome: RingOutcome) : Call
        data class DismissUpcoming(val alarmId: Long) : Call
        data class TriggerNow(val kind: RingKind, val sourceId: Long) : Call
        /** [watchMode]: the template's, null without one (the engine takes the alarm defaults). */
        data class Nap(val minutes: Int, val watchMode: WatchRingMode? = null) : Call
    }

    val calls = CopyOnWriteArrayList<Call>()
    val ring = MutableStateFlow(active)

    /** Every ring the engine holds; null = only [ring] (like the interface's default). */
    val allRings = MutableStateFlow<List<ActiveRing>?>(null)
    val next = MutableStateFlow<NextAlarm?>(null)
    var occurrences: Map<Long, Long?> = emptyMap()
    var snoozeResult = true

    override val activeRing: StateFlow<ActiveRing?> = ring.asStateFlow()
    override fun observeRings(): Flow<List<ActiveRing>> =
        kotlinx.coroutines.flow.combine(ring, allRings) { current, all -> all ?: listOfNotNull(current) }
    override fun ring(ringId: String): ActiveRing? = (allRings.value ?: listOfNotNull(ring.value)).firstOrNull { it.ringId == ringId }
    override val nextAlarm: StateFlow<NextAlarm?> = next.asStateFlow()
    override suspend fun rescheduleAll(reason: String) = Unit
    override suspend fun nextOccurrenceOf(alarmId: Long): Long? = occurrences[alarmId]
    override suspend fun skipNext(alarmId: Long) = Unit
    override suspend fun clearSkip(alarmId: Long) = Unit
    override suspend fun dismissUpcoming(alarmId: Long) {
        calls += Call.DismissUpcoming(alarmId)
    }
    override suspend fun startNap(minutes: Int, template: Alarm?): Long {
        calls += Call.Nap(minutes, template?.watch?.mode)
        return 0L
    }
    override suspend fun testRing(alarm: Alarm, delaySeconds: Int) = Unit
    override suspend fun snooze(ringId: String): Boolean {
        calls += Call.Snooze(ringId)
        return snoozeResult
    }
    override suspend fun dismiss(ringId: String, outcome: RingOutcome) {
        calls += Call.Dismiss(ringId, outcome)
    }
    override suspend fun startMission(ringId: String) = Unit
    override fun onMissionInteraction(ringId: String) = Unit
    override suspend fun completeMission(ringId: String) = Unit
    override suspend fun abandonMission(ringId: String) = Unit
    override suspend fun confirmAwake(ringId: String) = Unit
    override suspend fun scheduleTimer(timerId: Long, endAt: Long) = Unit
    override suspend fun cancelTimer(timerId: Long) = Unit
    override suspend fun triggerNow(kind: RingKind, sourceId: Long, alarm: Alarm) {
        calls += Call.TriggerNow(kind, sourceId)
    }
    override suspend fun integrityReport(repair: Boolean): IntegrityReport = IntegrityReport(0, 0, emptyList(), false, true, 0L)
}

/**
 * A SmartThings "server" inside OkHttp: an application interceptor that answers every request
 * (nothing touches the network) and records what was sent.
 */
class FakeSmartThingsServer(var handler: (RecordedRequest) -> FakeResponse) : Interceptor {
    data class RecordedRequest(val method: String, val url: String, val path: String, val headers: Map<String, String>, val body: String)
    data class FakeResponse(val code: Int, val body: String = "{}")

    val requests = CopyOnWriteArrayList<RecordedRequest>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val body = request.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }.orEmpty()
        val recorded = RecordedRequest(
            method = request.method,
            url = request.url.toString(),
            path = request.url.encodedPath,
            // Header names are case-insensitive (OkHttp lower-cases them in toMultimap()).
            headers = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER).apply {
                request.headers.names().forEach { name -> put(name, request.headers.values(name).joinToString(",")) }
            },
            body = body,
        )
        requests += recorded
        val answer = handler(recorded)
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(answer.code)
            .message("fake")
            .body(answer.body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    fun client(): OkHttpClient = OkHttpClient.Builder().addInterceptor(this).build()

    companion object {
        fun ok(body: String = "{}") = FakeResponse(200, body)
    }
}

fun Request.bearer(): String? = header("Authorization")?.removePrefix("Bearer ")

/** Runs `Dispatchers.Main` (viewModelScope) on a test dispatcher. */
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = kotlinx.coroutines.Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = kotlinx.coroutines.Dispatchers.resetMain()
}
