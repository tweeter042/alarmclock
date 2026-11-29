package io.github.tweeter042.alarmclock.feature.integrations.testing

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.HolidaySource
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.repository.HolidayRepository
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.CalendarEvent
import io.github.tweeter042.alarmclock.core.model.service.CalendarInfo
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.NewsHeadline
import io.github.tweeter042.alarmclock.core.model.service.NewsProvider
import io.github.tweeter042.alarmclock.core.model.service.PlaceResult
import io.github.tweeter042.alarmclock.core.model.service.Quote
import io.github.tweeter042.alarmclock.core.model.service.QuoteProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.feature.integrations.calendar.CalendarReader
import io.github.tweeter042.alarmclock.feature.integrations.common.HttpBody
import io.github.tweeter042.alarmclock.feature.integrations.common.HttpFetcher
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import io.github.tweeter042.alarmclock.feature.integrations.common.OfflineException
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayEvent
import io.github.tweeter042.alarmclock.feature.integrations.holiday.HolidayEventSource
import io.github.tweeter042.alarmclock.feature.integrations.weather.Coordinates
import io.github.tweeter042.alarmclock.feature.integrations.weather.DeviceLocator
import io.github.tweeter042.alarmclock.feature.integrations.weather.PlaceNamer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** The tests' clock: Sunday 29 November 2026, 07:10 in Bangkok. */
object TestTime {
    val ZONE: ZoneId = ZoneId.of("Asia/Bangkok")
    val NOW: ZonedDateTime = ZonedDateTime.of(2026, 11, 29, 7, 10, 0, 0, ZONE)
    val NOW_MILLIS: Long = NOW.toInstant().toEpochMilli()

    fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, ZONE).toInstant().toEpochMilli()
}

/** A clock for both the services ([IntegrationClock]) and the UI ([UiClock]); [now] can move. */
class FakeClock(var now: Long = TestTime.NOW_MILLIS, private val zone: ZoneId = TestTime.ZONE) : IntegrationClock, UiClock {
    override fun now(): Long = now
    override fun zone(): ZoneId = zone
    fun advanceMinutes(minutes: Long) {
        now += minutes * 60_000L
    }
}

/** Runs `Dispatchers.Main` (viewModelScope) on a test dispatcher. */
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> get() = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) = state.update(transform)
}

class FakeHolidayRepository(initial: List<Holiday> = emptyList()) : HolidayRepository {
    private var nextId = 1L
    val rows = MutableStateFlow(initial.map { if (it.id == 0L) it.copy(id = nextId++) else it })
    override fun observeAll(): Flow<List<Holiday>> = rows
    override suspend fun between(from: LocalDate, to: LocalDate): List<Holiday> =
        rows.value.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedBy { it.date }
    override suspend fun upsert(holiday: Holiday): Long {
        val id = if (holiday.id == 0L) nextId++ else holiday.id
        rows.update { list -> list.filterNot { it.id == id } + holiday.copy(id = id) }
        return id
    }
    override suspend fun delete(id: Long) = rows.update { list -> list.filterNot { it.id == id } }
    override suspend fun replaceSource(source: HolidaySource, holidays: List<Holiday>) {
        rows.update { list -> list.filterNot { it.source == source } + holidays.map { it.copy(id = nextId++, source = source) } }
    }
}

class FakeLocationAlarmRepository(initial: List<LocationAlarm> = emptyList()) : LocationAlarmRepository {
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1
    val rows = MutableStateFlow(initial)
    override fun observe(): Flow<List<LocationAlarm>> = rows
    override suspend fun getAll(): List<LocationAlarm> = rows.value
    override suspend fun get(id: Long): LocationAlarm? = rows.value.firstOrNull { it.id == id }
    override suspend fun upsert(alarm: LocationAlarm): Long {
        val id = if (alarm.id == 0L) nextId++ else alarm.id
        rows.update { list -> (list.filterNot { it.id == id } + alarm.copy(id = id)).sortedBy { it.id } }
        return id
    }
    override suspend fun delete(id: Long) = rows.update { list -> list.filterNot { it.id == id } }
}

class FakeCalendarRuleRepository(initial: List<CalendarAlarmRule> = emptyList()) : CalendarRuleRepository {
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1
    val rows = MutableStateFlow(initial)
    override fun observe(): Flow<List<CalendarAlarmRule>> = rows
    override suspend fun getAll(): List<CalendarAlarmRule> = rows.value
    override suspend fun get(id: Long): CalendarAlarmRule? = rows.value.firstOrNull { it.id == id }
    override suspend fun upsert(rule: CalendarAlarmRule): Long {
        val id = if (rule.id == 0L) nextId++ else rule.id
        rows.update { list -> (list.filterNot { it.id == id } + rule.copy(id = id)).sortedBy { it.id } }
        return id
    }
    override suspend fun delete(id: Long) = rows.update { list -> list.filterNot { it.id == id } }
}

class FakeAlarmRepository(initial: List<Alarm> = emptyList()) : AlarmRepository {
    val rows = MutableStateFlow(initial)
    override fun observeAlarms(): Flow<List<Alarm>> = rows
    override fun observeAlarm(id: Long): Flow<Alarm?> = rows.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getAlarm(id: Long): Alarm? = rows.value.firstOrNull { it.id == id }
    override suspend fun getAlarms(): List<Alarm> = rows.value
    override suspend fun upsert(alarm: Alarm): Long = alarm.id.also { id -> rows.update { list -> list.filterNot { it.id == id } + alarm } }
    override suspend fun delete(id: Long) = rows.update { list -> list.filterNot { it.id == id } }
    override suspend fun setEnabled(id: Long, enabled: Boolean) = update(id) { it.copy(enabled = enabled) }
    override suspend fun update(id: Long, transform: (Alarm) -> Alarm) = rows.update { list -> list.map { if (it.id == id) transform(it) else it } }
    override fun observeGroups(): Flow<List<AlarmGroup>> = MutableStateFlow(emptyList())
    override suspend fun getGroups(): List<AlarmGroup> = emptyList()
    override suspend fun upsertGroup(group: AlarmGroup): Long = 0L
    override suspend fun deleteGroup(id: Long) = Unit
    override suspend fun setGroupEnabled(id: Long, enabled: Boolean) = Unit
}

class FakeWeatherProvider(
    var snapshot: WeatherSnapshot? = null,
    /** Null: succeed with [snapshot] when there is one, else fail offline. */
    var refreshResult: (() -> Result<WeatherSnapshot>)? = null,
    var places: Result<List<PlaceResult>> = Result.success(emptyList()),
    var condition: Result<WeatherCondition> = Result.success(WeatherCondition.CLEAR),
) : WeatherProvider {
    val flow = MutableStateFlow(snapshot)
    var refreshCalls = 0
    val searches = mutableListOf<Pair<String, String>>()
    override val latest: Flow<WeatherSnapshot?> get() = flow
    override suspend fun refresh(force: Boolean): Result<WeatherSnapshot> {
        refreshCalls++
        val result = refreshResult?.invoke() ?: snapshot?.let { Result.success(it) } ?: Result.failure(OfflineException())
        return result.onSuccess { snapshot = it; flow.value = it }
    }
    override suspend fun cached(maxAgeMinutes: Int): WeatherSnapshot? = snapshot
    override suspend fun conditionAt(atMillis: Long): Result<WeatherCondition> = condition
    override suspend fun searchPlaces(query: String, languageTag: String): Result<List<PlaceResult>> {
        searches += query to languageTag
        return places
    }
}

class FakeCalendarSource(
    var permission: Boolean = true,
    var calendarList: List<CalendarInfo> = emptyList(),
    var eventList: List<CalendarEvent> = emptyList(),
    var holidayEventList: List<HolidayEvent> = emptyList(),
    /** False: the provider fails (like ContentCalendarSource: no events, or null from readEvents). */
    var readable: Boolean = true,
) : CalendarSource, CalendarReader, HolidayEventSource {
    var eventQueries = 0
    override fun hasPermission(): Boolean = permission
    override suspend fun calendars(): List<CalendarInfo> = if (permission) calendarList else emptyList()
    override suspend fun events(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent> =
        readEvents(fromMillis, toMillis, calendarIds).orEmpty()
    override suspend fun readEvents(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<CalendarEvent>? {
        eventQueries++
        if (!permission || !readable) return null
        return eventList.filter { it.end > fromMillis && it.begin < toMillis && (calendarIds.isEmpty() || it.calendarId in calendarIds) }
    }
    override suspend fun holidayEvents(fromMillis: Long, toMillis: Long, calendarIds: List<Long>): List<HolidayEvent> =
        holidayEventList.filter { it.calendarId in calendarIds && it.end > fromMillis && it.begin < toMillis }
}

/** Answers GETs from a table of URL prefixes (or fails like a phone without signal). */
internal class FakeHttp(private val responses: MutableMap<String, () -> HttpBody> = mutableMapOf()) : HttpFetcher {
    val requests = mutableListOf<String>()
    fun respond(prefix: String, body: String) {
        responses[prefix] = { HttpBody(body.toByteArray(), "application/json") }
    }
    fun fail(prefix: String, error: Exception) {
        responses[prefix] = { throw error }
    }
    override suspend fun get(url: String, accept: String?, maxBytes: Long): HttpBody {
        requests += url
        val match = responses.entries.firstOrNull { url.startsWith(it.key) } ?: throw OfflineException()
        return match.value()
    }
}

class FakeLocator(
    var permission: Boolean = true,
    var precise: Boolean = true,
    var current: Coordinates? = Coordinates(13.7466, 100.5393),
    var last: Coordinates? = null,
) : DeviceLocator {
    override fun hasPermission(): Boolean = permission
    override fun hasPrecisePermission(): Boolean = precise
    override fun isLocationEnabled(): Boolean = true
    override suspend fun currentLocation(timeoutMillis: Long, precise: Boolean): Coordinates? = if (permission) current else null
    override suspend fun lastKnown(): Coordinates? = if (permission) last else null
}

class FakeNamer(var name: String? = "Pathum Wan") : PlaceNamer {
    var calls = 0
    override suspend fun nameFor(coordinates: Coordinates, languageTag: String): String? {
        calls++
        return name
    }
}

class FakeNews(var result: Result<List<NewsHeadline>> = Result.success(emptyList())) : NewsProvider {
    var calls = 0
    override suspend fun headlines(limit: Int): Result<List<NewsHeadline>> {
        calls++
        return result.map { it.take(limit) }
    }
}

class FakeQuotes(private val text: String = "Small steps still move you forward.") : QuoteProvider {
    override fun quoteOfTheDay(date: LocalDate, languageTag: String): Quote = Quote(text)
}

/** Records triggerNow calls; everything else is inert. */
class FakeAlarmEngine : AlarmEngine {
    val triggered = mutableListOf<Triple<RingKind, Long, Alarm>>()
    override val activeRing: StateFlow<ActiveRing?> = MutableStateFlow(null)
    override val nextAlarm: StateFlow<NextAlarm?> = MutableStateFlow(null)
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
    override suspend fun triggerNow(kind: RingKind, sourceId: Long, alarm: Alarm) {
        triggered += Triple(kind, sourceId, alarm)
    }
    override suspend fun integrityReport(repair: Boolean): IntegrityReport =
        IntegrityReport(0, 0, emptyList(), repaired = false, systemNextAlarmMatches = true, checkedAt = 0L)
}

/** Reads a test fixture from src/test/resources/fixtures. */
fun fixture(name: String): String =
    requireNotNull(FakeClock::class.java.classLoader?.getResource("fixtures/$name")) { "missing fixture $name" }.readText()

fun fixtureBytes(name: String): ByteArray =
    requireNotNull(FakeClock::class.java.classLoader?.getResource("fixtures/$name")) { "missing fixture $name" }.readBytes()
