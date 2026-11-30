package io.github.tweeter042.alarmclock.core.model.service

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.entity.Holiday
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

// ---------------------------------------------------------------------------------------------
// Weather (feature:integrations, Open-Meteo; no API key)
// ---------------------------------------------------------------------------------------------

@Serializable
data class WeatherSnapshot(
    val temperatureC: Double,
    val apparentTemperatureC: Double? = null,
    val condition: WeatherCondition,
    /** WMO weather code from Open-Meteo. */
    val weatherCode: Int,
    val highC: Double? = null,
    val lowC: Double? = null,
    /** 0..100 */
    val precipitationChance: Int? = null,
    val placeName: String? = null,
    val isDay: Boolean = true,
    val fetchedAt: Long,
)

@Serializable
data class PlaceResult(
    val name: String,
    val admin: String? = null,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double,
)

interface WeatherProvider {
    /** Last cached snapshot (persisted), updated by [refresh]. */
    val latest: Flow<WeatherSnapshot?>

    /** Fetches fresh data (unless a snapshot younger than 15 min exists and !force). */
    suspend fun refresh(force: Boolean = false): Result<WeatherSnapshot>

    /** Cached snapshot if not older than [maxAgeMinutes], else null. Never hits the network. */
    suspend fun cached(maxAgeMinutes: Int = 180): WeatherSnapshot?

    /** Forecast condition around [atMillis] (hourly forecast), for weather-adjusted alarms. */
    suspend fun conditionAt(atMillis: Long): Result<WeatherCondition>

    suspend fun searchPlaces(query: String, languageTag: String): Result<List<PlaceResult>>
}

// ---------------------------------------------------------------------------------------------
// Holidays (feature:integrations)
// ---------------------------------------------------------------------------------------------

interface HolidayProvider {
    /** Enabled holiday dates in [from]..[to] (inclusive) from all enabled sources. */
    suspend fun holidayDates(from: LocalDate, to: LocalDate): Set<LocalDate>

    /** All holidays (enabled or not) in a year, from all sources, sorted by date. */
    suspend fun holidaysIn(year: Int): List<Holiday>

    /** Re-imports holidays from the calendars selected in settings. Returns the number imported. */
    suspend fun importFromCalendars(): Result<Int>
}

// ---------------------------------------------------------------------------------------------
// Calendar (feature:integrations, CalendarContract)
// ---------------------------------------------------------------------------------------------

data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val color: Int,
    /** Heuristic: looks like a public-holiday calendar. */
    val looksLikeHolidays: Boolean,
    /** The account's type, e.g. "com.google" (CalendarContract ACCOUNT_TYPE; blank when unknown). */
    val accountType: String = "",
    /** The owner account: a Google calendar's own address (blank when unknown). */
    val ownerAccount: String = "",
)

@Serializable
data class CalendarEvent(
    val id: Long,
    val calendarId: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val location: String? = null,
)

interface CalendarSource {
    fun hasPermission(): Boolean
    suspend fun calendars(): List<CalendarInfo>
    /** Instances overlapping [fromMillis, toMillis). Empty [calendarIds] = all calendars. */
    suspend fun events(fromMillis: Long, toMillis: Long, calendarIds: List<Long> = emptyList()): List<CalendarEvent>
}

// ---------------------------------------------------------------------------------------------
// SmartThings (feature:connected)
// ---------------------------------------------------------------------------------------------

@Serializable
data class SmartDevice(
    val id: String,
    val name: String,
    val roomName: String? = null,
    /** SmartThings capability ids, e.g. "switch", "switchLevel", "colorTemperature". */
    val capabilities: Set<String> = emptySet(),
)

@Serializable
data class SmartScene(val id: String, val name: String, val icon: String? = null)

/** Where the smart-home connection stands, as its setup screen shows it. */
enum class SmartHomeConnection {
    /** Not set up on this phone (no sign-in or token). */
    NOT_SET_UP,

    /** Set up, but switched off for alarms. */
    PAUSED,

    /** Set up and on; the service has not refused the sign-in since it last worked. */
    CONNECTED,

    /** The service refused the token or sign-in (expired, revoked): only signing in again helps. */
    SIGN_IN_AGAIN,
}

interface SmartHomeController {
    val isConfigured: Flow<Boolean>

    /**
     * The connection as the user should see it (e.g. a settings summary): set up or not, paused,
     * and whether the service refused the sign-in at its last call. Read from what is stored, it
     * never calls the service. Default: from [isConfigured] only ([SmartHomeConnection.CONNECTED]
     * or [SmartHomeConnection.NOT_SET_UP]).
     */
    val connection: Flow<SmartHomeConnection>
        get() = isConfigured.map { if (it) SmartHomeConnection.CONNECTED else SmartHomeConnection.NOT_SET_UP }

    suspend fun testConnection(): Result<Unit>
    suspend fun devices(): Result<List<SmartDevice>>
    suspend fun scenes(): Result<List<SmartScene>>
    suspend fun runScene(sceneId: String): Result<Unit>
    suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit>
    suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit>
    suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit>

    /**
     * Dims the lights among [deviceIds] slowly down to [percent] (bedtime): from each light's own
     * brightness, a little every 30 seconds for about [minutes] minutes. Only lights that are on
     * and brighter than [percent] are dimmed; none is switched on or made brighter, and a light
     * someone switches off or sets by hand meanwhile is left alone from then on. Returns once the
     * dimming has started: it goes on in the background, and the implementation tells the user if
     * it fails there. The default sets [percent] at once ([setLevel]), for implementations
     * without a background ramp.
     */
    suspend fun dimSlowly(deviceIds: List<String>, percent: Int, minutes: Int): Result<Unit> = setLevel(deviceIds, percent)
}

// ---------------------------------------------------------------------------------------------
// Galaxy Watch bridge, phone side (feature:connected). Protocol: shared:wearprotocol.
// ---------------------------------------------------------------------------------------------

data class WearNode(val id: String, val displayName: String, val nearby: Boolean)

interface WearBridge {
    val nodes: Flow<List<WearNode>>
    suspend fun refreshNodes(): List<WearNode>
    /** Pushes the full alarm list + next alarm (DataClient item, survives disconnects). */
    suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?)
    suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean)
    suspend fun ringStarted(ring: ActiveRing)
    suspend fun ringSnoozed(ringId: String, until: Long)
    suspend fun ringStopped(ringId: String, outcome: RingOutcome)
    /** Asks the watch to start light-sleep monitoring for a smart-wake window. */
    suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long)

    /**
     * True if this bridge reports, through [watchRinging], every phone ring the watch actually
     * rings. WATCH_ONLY alarms then keep the phone silent only once the watch has confirmed
     * (within 15 s of the ring start, at most 60 s in all); bridges that do not confirm keep the
     * phone silent for 60 s whenever a watch is nearby.
     */
    val confirmsRinging: Boolean get() = false

    /**
     * Ring ids ([ActiveRing.ringId]) of phone rings the watch reports ringing (watch → phone
     * `MSG_WATCH_RINGING`), as they arrive: a hot flow, collected for the whole process lifetime.
     * A report that names no ring id (the watch rang from its own schedule) is matched by the
     * bridge to the phone ring of that alarm and occurrence. Emitting the same id again (a resumed
     * snooze) is expected. Never throws; empty by default.
     */
    fun watchRinging(): Flow<String> = emptyFlow()

    /**
     * The timers the watch app runs itself, for the phone's timer screen ("On watch"): what the
     * watch last published, and whether it is in reach now. Never throws; empty by default, while
     * watch sync is off and when no watch publishes timers.
     */
    fun watchTimers(): Flow<WatchTimers> = flowOf(WatchTimers())

    /**
     * Asks the watch to apply [action] to its timer [timerId] exactly like its own buttons (the
     * watch owns its timers and rings them). True when a watch received the request: the result
     * arrives through [watchTimers]. False by default, while watch sync is off and when no watch is
     * in reach. Never throws.
     */
    suspend fun sendWatchTimerAction(timerId: Long, action: RemoteTimerAction): Boolean = false
}

/** What one device asks the other to do with a timer the other owns (it applies it like its own buttons). */
enum class RemoteTimerAction {
    /** RUNNING → PAUSED. */
    PAUSE,

    /** PAUSED or IDLE → RUNNING. */
    RESUME,

    /** "+1 min": a running or paused timer gets a minute more, a ringing one runs again for a minute. */
    ADD_MINUTE,

    /** Back to its full length, not running. */
    RESET,

    DELETE,

    /** Stops a ringing timer (Stop); nothing in any other state. */
    STOP,
}

/**
 * The watch's own timers as the phone shows them under "On watch" ([WearBridge.watchTimers]). The
 * ids are the watch's (a separate range from phone timer ids); sound and vibration fields are
 * unused. A timer's [TimerModel.endAt] is the watch's wall-clock end, so the phone counts it down
 * itself.
 */
data class WatchTimers(
    /** The watch's timers, oldest first. */
    val timers: List<TimerModel> = emptyList(),
    /**
     * False while the watch is out of reach: [timers] are what it last published, so they must not
     * be counted down or changed (the phone shows "Not connected").
     */
    val connected: Boolean = false,
) {
    companion object {
        /** A running watch timer this long past its end that the watch never reported ringing is out of touch. */
        const val STALE_AFTER_END_MILLIS = 60_000L

        /** [timer] ended so long ago without the watch saying it rang that it must not be shown counting ([STALE_AFTER_END_MILLIS]). */
        fun isStale(timer: TimerModel, now: Long): Boolean {
            val endAt = timer.endAt ?: return false
            return timer.state == TimerState.RUNNING && now - endAt > STALE_AFTER_END_MILLIS
        }
    }
}

/**
 * The phone's timers and stopwatch as the Galaxy Watch may change them: feature:clock implements
 * it, :app hands it to feature:connected, which receives the watch's requests. Every change goes
 * through the same code as the clock screens and notification buttons, so the alarm engine
 * schedules, rings and stops the timer and the notifications follow. Never throws.
 */
interface PhoneClockControl {
    /** Applies [action] from the watch to phone timer [timerId]. True when the timer changed. */
    suspend fun applyTimerAction(timerId: Long, action: RemoteTimerAction): Boolean = false

    /**
     * Takes over the watch's stopwatch [state] if it is newer than the phone's
     * ([StopwatchState.updatedAt]; or the phone's was never used since change times exist), with
     * the effects of a change on the phone (its notification). True when it was taken over.
     */
    suspend fun adoptStopwatch(state: StopwatchState): Boolean = false

    /** Changes nothing (tests, a build without feature:clock). */
    object None : PhoneClockControl
}

// ---------------------------------------------------------------------------------------------
// Health Connect sleep data (feature:connected) — Samsung Health syncs Galaxy Watch sleep here.
// ---------------------------------------------------------------------------------------------

enum class HealthAvailability { AVAILABLE, NOT_INSTALLED, UPDATE_REQUIRED, NOT_SUPPORTED }

enum class SleepStageType { AWAKE, LIGHT, DEEP, REM, SLEEPING, OUT_OF_BED, UNKNOWN }

data class SleepStageInfo(val start: Long, val end: Long, val stage: SleepStageType)

data class SleepSessionInfo(
    val start: Long,
    val end: Long,
    val title: String?,
    val stages: List<SleepStageInfo>,
    /** Data origin package, e.g. "com.sec.android.app.shealth". */
    val source: String?,
)

interface HealthSleepSource {
    fun availability(): HealthAvailability
    suspend fun hasPermissions(): Boolean
    suspend fun sleepSessions(fromMillis: Long, toMillis: Long): Result<List<SleepSessionInfo>>
}

// ---------------------------------------------------------------------------------------------
// Music apps (feature:connected)
// ---------------------------------------------------------------------------------------------

interface MusicLauncher {
    /** Installed music apps that can be opened after dismiss (Spotify, YouTube Music, …). */
    fun installedTargets(): List<OpenAppTarget>
    /** Opens [target] (deep link if present). Must be called from a foreground activity context. */
    fun launch(context: Context, target: OpenAppTarget): Boolean
    /** Experimental: tries to make Spotify play [uri]. Returns true only if playback was confirmed. */
    suspend fun startSpotifyPlayback(uri: String): Boolean
    fun stopSpotifyPlayback()

    /**
     * Whether the playback [startSpotifyPlayback] last confirmed still plays on this phone: true
     * while it does; false once it paused, stopped or failed, its session ended, or it moved to
     * another device (Spotify Connect). A hot flow that gives every new collector the latest value;
     * the alarm engine watches it for the whole ring and plays its own tone again when Spotify
     * stops. Never throws; empty by default (playback not watched).
     */
    fun spotifyPlaying(): Flow<Boolean> = emptyFlow()
}

// ---------------------------------------------------------------------------------------------
// Speech + briefing (feature:integrations)
// ---------------------------------------------------------------------------------------------

interface Speaker {
    /** Speaks [text]; suspends until finished or stopped. Returns false if TTS was unavailable. */
    suspend fun speak(text: String, languageTag: String, ratePercent: Int = 100, useAlarmStream: Boolean = true): Boolean
    fun stop()
    suspend fun isLanguageAvailable(languageTag: String): Boolean
}

@Serializable
data class Quote(val text: String, val author: String? = null)

@Serializable
data class NewsHeadline(val title: String, val link: String? = null, val source: String? = null, val publishedAt: Long? = null)

data class Briefing(
    val spokenText: String,
    val weather: WeatherSnapshot?,
    val events: List<CalendarEvent>,
    val quote: Quote?,
    val headlines: List<NewsHeadline>,
    /**
     * False when the calendar could not be read (no permission, provider unavailable, e.g. before
     * the first unlock): an empty [events] then means "unknown", not "no events today".
     */
    val eventsAvailable: Boolean = true,
)

interface BriefingComposer {
    /** Builds the morning briefing for [alarm] at [atMillis] in [languageTag] ("en"/"th"). Uses cached data first. */
    suspend fun compose(alarm: Alarm, atMillis: Long, languageTag: String): Briefing
}

interface QuoteProvider {
    fun quoteOfTheDay(date: LocalDate, languageTag: String): Quote
}

interface NewsProvider {
    suspend fun headlines(limit: Int = 5): Result<List<NewsHeadline>>
}

// ---------------------------------------------------------------------------------------------
// Backup (core:data) and app info
// ---------------------------------------------------------------------------------------------

@Serializable
data class BackupSummary(
    val alarms: Int,
    val groups: Int,
    val timers: Int,
    val worldClocks: Int,
    val holidays: Int,
    val other: Int,
    val createdAt: Long,
    val appVersion: String,
)

interface BackupManager {
    /** Writes a JSON backup (no secrets/tokens). */
    suspend fun exportTo(out: OutputStream): Result<BackupSummary>
    /** Restores a backup. [replace] = wipe existing data first; otherwise merge as new items. */
    suspend fun importFrom(input: InputStream, replace: Boolean): Result<BackupSummary>
    /** Writes a dated backup into the SAF folder from settings.backup.treeUri. Returns the document URI. */
    suspend fun autoBackupNow(): Result<String>
}

@Serializable
data class LocalizedText(val en: String, val th: String) {
    fun get(languageTag: String): String = if (languageTag.startsWith("th")) th else en
}

@Serializable
data class ChangelogEntry(
    val versionName: String,
    val versionCode: Int,
    /** ISO date, e.g. "2026-11-27". */
    val date: String,
    /** Short list shown in the "What's new" sheet. */
    val highlights: List<LocalizedText> = emptyList(),
    val new: List<LocalizedText> = emptyList(),
    val improved: List<LocalizedText> = emptyList(),
    val fixed: List<LocalizedText> = emptyList(),
)

interface ChangelogRepository {
    /** Newest first. Read from app assets `changelog.json`. */
    suspend fun entries(): List<ChangelogEntry>
    suspend fun entryFor(versionCode: Int): ChangelogEntry?
}

data class BuildInfo(
    val applicationId: String,
    val versionName: String,
    val versionCode: Int,
    /** ISO-8601 build timestamp. */
    val buildDate: String,
    /** AI model used to develop the app (from local.properties). Blank = not specified. */
    val aiModelName: String,
    val isDebug: Boolean,
)
