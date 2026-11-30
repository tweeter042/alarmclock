package io.github.tweeter042.alarmclock.wear

import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.RingBook
import io.github.tweeter042.alarmclock.wear.schedule.AlarmRegistrar
import io.github.tweeter042.alarmclock.wear.schedule.SmartWakeTarget
import io.github.tweeter042.alarmclock.wear.schedule.WatchTrigger
import io.github.tweeter042.alarmclock.wear.surfaces.SurfaceTexts
import io.github.tweeter042.alarmclock.wear.sync.PhoneLink
import io.github.tweeter042.alarmclock.wear.sync.PhoneNode
import io.github.tweeter042.alarmclock.wear.sync.SyncedItem
import io.github.tweeter042.alarmclock.wear.ui.format.AmPm
import io.github.tweeter042.alarmclock.wear.ui.format.WatchFormats
import java.time.ZoneId
import java.time.ZonedDateTime

/** Shared test data: Sunday 29 November 2026, 22:30 in Bangkok. */
object Fixtures {
    val ZONE: ZoneId = ZoneId.of("Asia/Bangkok")
    val NOW: Long = ZonedDateTime.of(2026, 11, 29, 22, 30, 0, 0, ZONE).toInstant().toEpochMilli()
    const val MINUTE = 60_000L
    const val HOUR = 60 * MINUTE

    /** Monday 30 November 2026 at [hour]:[minute] in Bangkok. */
    fun tomorrowAt(hour: Int, minute: Int): Long = ZonedDateTime.of(2026, 11, 30, hour, minute, 0, 0, ZONE).toInstant().toEpochMilli()

    fun alarm(
        id: Long,
        hour: Int = 6,
        minute: Int = 30,
        enabled: Boolean = true,
        label: String = "Work",
        next: Long? = if (enabled) tomorrowAt(hour, minute) else null,
        mode: WatchRingMode = WatchRingMode.PHONE_AND_WATCH,
        missions: List<MissionType> = emptyList(),
        smartWake: Boolean = false,
        window: Int = 30,
        snoozeAllowed: Boolean = true,
        snoozeMinutes: Int = 5,
        ringMinutes: Int = 10,
        /** The phone's upcoming occurrences (empty = an older phone: only [next]). */
        upcoming: List<Long> = emptyList(),
    ) = WearAlarm(
        id = id,
        enabled = enabled,
        hour = hour,
        minute = minute,
        label = label,
        repeatSummaryEn = "Weekdays",
        repeatSummaryTh = "วันธรรมดา",
        nextOccurrenceAt = next,
        watchMode = mode,
        watchSound = false,
        vibration = VibrationPattern.HEARTBEAT,
        snoozeAllowed = snoozeAllowed,
        snoozeMinutes = snoozeMinutes,
        ringDurationMinutes = ringMinutes,
        missions = missions,
        smartWake = smartWake,
        smartWakeWindowMinutes = window,
        upcomingOccurrences = upcoming,
    )

    /** [hour]:[minute] on the day [days] after Monday 30 November 2026 in Bangkok. */
    fun dayAt(days: Long, hour: Int = 6, minute: Int = 30): Long =
        ZonedDateTime.of(2026, 11, 30, hour, minute, 0, 0, ZONE).plusDays(days).toInstant().toEpochMilli()

    fun payload(vararg alarms: WearAlarm, generatedAt: Long = NOW, next: NextAlarm? = null, use24h: Boolean = true, language: String = "en") =
        WearAlarmsPayload(alarms.toList(), next, use24h, language, generatedAt)

    fun ring(
        alarmId: Long,
        occurrenceAt: Long,
        ringId: String = "ring-$alarmId",
        kind: RingKind = RingKind.ALARM,
        startedAt: Long = occurrenceAt,
        missions: List<MissionType> = emptyList(),
        snoozeAllowed: Boolean = true,
    ) = WearRingPayload(
        ringId = ringId,
        alarmId = alarmId,
        occurrenceAt = occurrenceAt,
        kind = kind,
        label = "Work",
        startedAt = startedAt,
        snoozeAllowed = snoozeAllowed,
        snoozeMinutes = 5,
        missions = missions,
        vibration = VibrationPattern.BASIC,
        watchSound = false,
    )
}

class FakeClock(var nowMillis: Long = Fixtures.NOW, var elapsedMillis: Long = 1_000_000L, var boot: Int = 7) : WatchClock {
    override fun now(): Long = nowMillis

    override fun elapsed(): Long = elapsedMillis

    override fun bootCount(): Int = boot

    fun advance(millis: Long) {
        nowMillis += millis
        elapsedMillis += millis
    }
}

class FakePhoneLink(var reachable: Boolean = true) : PhoneLink {
    val sent = mutableListOf<Pair<String, ByteArray>>()
    var items: List<SyncedItem> = emptyList()
    var opened = 0

    /** The watch's own items as written (the Data Layer takes them while the phone is away, too). */
    val data = LinkedHashMap<String, ByteArray>()
    val puts = mutableListOf<String>()

    override suspend fun putData(path: String, data: ByteArray): Boolean {
        puts += path
        this.data[path] = data
        return true
    }

    val paths: List<String> get() = sent.map { it.first }

    override suspend fun phones(): List<PhoneNode> = if (reachable) listOf(PhoneNode("phone", "Galaxy S24 Ultra")) else emptyList()

    override suspend fun send(path: String, data: ByteArray): Boolean {
        if (!reachable) return false
        sent += path to data
        return true
    }

    override suspend fun syncedItems(): List<SyncedItem> = items

    override suspend fun openOnPhone(): Boolean {
        if (!reachable) return false
        opened++
        return true
    }
}

class FakeRegistrar : AlarmRegistrar {
    var registered: List<WatchTrigger> = emptyList()
    val cancelled = mutableListOf<WatchTrigger>()
    var kicks = 0

    override fun apply(triggers: List<WatchTrigger>, previous: List<WatchTrigger>) {
        val planned = triggers.map { it.identity }.toSet()
        cancelled += previous.filter { it.identity !in planned }
        registered = triggers
    }

    override fun kick(delayMillis: Long) {
        kicks++
    }
}

class FakeHosts : EngineHosts {
    var ringing: RingBook? = null
    val smartWakes = mutableListOf<SmartWakeTarget>()
    var surfaceRefreshes = 0
    val languages = mutableListOf<String>()
    val tests = mutableListOf<Pair<WearTestVibration, String>>()

    /** Ring notifications posted again after being swiped away (ring seqs). */
    val reposts = mutableListOf<Long>()

    override fun testVibration(test: WearTestVibration, language: String) {
        tests += test to language
    }

    override fun repostRing(book: RingBook, seq: Long) {
        reposts += seq
    }

    override fun ringsChanged(book: RingBook) {
        ringing = book
    }

    override fun startSmartWake(target: SmartWakeTarget) {
        smartWakes += target
    }

    override fun surfacesChanged(state: WatchState) {
        surfaceRefreshes++
    }

    override fun languageChanged(language: String) {
        languages += language
    }
}

/** English surface texts without Android resources. */
class FakeSurfaceTexts(private val zone: ZoneId = Fixtures.ZONE) : SurfaceTexts {
    override val amPm = AmPm("AM", "PM")
    override val nextAlarm = "Next alarm"
    override val noAlarms = "No alarms on"
    override val notSynced = "Not synced yet"
    override val off = "Off"
    override val updating = "Updating…"
    override val turnOff = "Turn off"
    override val turnOn = "Turn on"
    override val nap20 = "Nap 20 min"
    override val none = "None"

    override fun napUntil(time: String) = "Nap until $time"

    override fun until(from: Long, to: Long): String {
        val left = WatchFormats.until(from, to)
        return "in ${left.hours} h ${left.minutes} min"
    }

    override fun day(at: Long, now: Long) = when (WatchFormats.dayRelation(at, now, zone)) {
        io.github.tweeter042.alarmclock.wear.ui.format.DayRelation.TODAY -> "Today"
        io.github.tweeter042.alarmclock.wear.ui.format.DayRelation.TOMORROW -> "Tomorrow"
        io.github.tweeter042.alarmclock.wear.ui.format.DayRelation.LATER -> "Later"
    }

    override fun kindTitle(kind: RingKind) = if (kind == RingKind.NAP) "Nap" else "Alarm"

    override fun dayAndUntil(day: String, until: String) = "$day · $until"

    override fun complicationDescription(text: String) = "Next alarm $text"
}
