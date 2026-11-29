package io.github.tweeter042.alarmclock.shared.wear

import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDefaults
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/**
 * Phone ⇄ Galaxy Watch protocol over the Wearable Data Layer.
 * Both apps have the same applicationId and signing key (required by the Data Layer).
 *
 * State lives in DataClient items (delivered even after reconnecting); events are MessageClient
 * messages (best effort). Every payload is UTF-8 JSON encoded with [WearCodec].
 *
 * Watch-side alarm ownership: the PHONE computes occurrences (holidays, groups, skips, rotation)
 * and sends `nextOccurrenceAt` (and `upcomingOccurrences`) per alarm. The WATCH schedules its own
 * exact alarms from that so it rings even when the phone is out of reach. Rings are correlated by
 * (alarmId, occurrenceAt).
 *
 * Timers and the stopwatch (ClockSync.kt): each device owns the timers it started and publishes
 * them ([WearPaths.PHONE_TIMERS], [WearPaths.WATCH_TIMERS]); the other device shows them and sends
 * [WearTimerCommand]s ([WearPaths.MSG_TIMER_COMMAND]) that the owner applies like its own buttons.
 * The stopwatch is shared: each device publishes its copy and takes over the other's when it is
 * newer ([StopwatchSync]).
 *
 * Compatibility: phone and watch apps are updated together, but either may briefly run an older
 * build. Every field added after the first release has a default that reproduces the old
 * behaviour, so payloads written without it still decode (ModelJson ignores unknown keys). New
 * features use new paths, which older builds ignore. Each listener service's manifest filter
 * covers the paths it receives (watch: every `/alarmclock` item and message; phone: every
 * `/alarmclock` message and the watch's items [WearPaths.WATCH_TIMERS] and
 * [WearPaths.WATCH_STOPWATCH]).
 */
object WearPaths {
    // DataClient items (phone → watch state)
    const val ALARMS = "/alarmclock/alarms"
    const val APPEARANCE = "/alarmclock/appearance"
    /** The phone's own timers ([WearTimersPayload]); removed while watch sync is off. */
    const val PHONE_TIMERS = "/alarmclock/phone-timers"
    /** The phone's copy of the shared stopwatch ([WearStopwatchPayload]); removed while watch sync is off. */
    const val PHONE_STOPWATCH = "/alarmclock/phone-stopwatch"

    // DataClient items (watch → phone state)
    /** The watch's own timers ([WearTimersPayload]). */
    const val WATCH_TIMERS = "/alarmclock/watch-timers"
    /** The watch's copy of the shared stopwatch ([WearStopwatchPayload]). */
    const val WATCH_STOPWATCH = "/alarmclock/watch-stopwatch"

    // Messages either way
    /**
     * [WearTimerCommand] for a timer of the device that receives it (its owner): pause, resume,
     * +1 min, reset, delete or stop it, exactly like its own buttons, then publish the result.
     */
    const val MSG_TIMER_COMMAND = "/alarmclock/msg/timer-command"

    // Messages phone → watch
    const val MSG_RING_STARTED = "/alarmclock/msg/ring-started"
    const val MSG_RING_SNOOZED = "/alarmclock/msg/ring-snoozed"
    const val MSG_RING_STOPPED = "/alarmclock/msg/ring-stopped"
    const val MSG_SMART_WAKE_START = "/alarmclock/msg/smart-wake-start"
    /**
     * "Test vibration on watch" ([WearTestVibration]): the watch vibrates once, without a ring, a
     * ring screen or any effect on its alarms. Replaces the former TEST ring whose ring id started
     * with "watch-test-".
     */
    const val MSG_TEST_VIBRATION = "/alarmclock/msg/test-vibration"

    // Messages watch → phone
    const val MSG_WATCH_SNOOZE = "/alarmclock/msg/watch-snooze"
    const val MSG_WATCH_DISMISS = "/alarmclock/msg/watch-dismiss"
    /**
     * The watch is ringing ([WearRingAction]): sent whenever a ring starts sounding on the watch —
     * from its own schedule or snooze (ringId null if it has not heard of the phone's ring yet),
     * and for a phone RING_STARTED (with the phone's ring id). The phone keeps a WATCH_ONLY alarm
     * silent only while the watch confirms this way (AlarmEngine / WearBridge.watchRinging).
     */
    const val MSG_WATCH_RINGING = "/alarmclock/msg/watch-ringing"
    const val MSG_SMART_WAKE_TRIGGER = "/alarmclock/msg/smart-wake-trigger"
    const val MSG_REQUEST_SYNC = "/alarmclock/msg/request-sync"
    const val MSG_TOGGLE_ALARM = "/alarmclock/msg/toggle-alarm"
    const val MSG_NAP = "/alarmclock/msg/nap"

    /** Capability names declared in res/values/wear.xml of each app. */
    const val CAPABILITY_PHONE = "alarmclock_phone"
    const val CAPABILITY_WATCH = "alarmclock_watch"
}

/** Missions the watch can run itself. Others show "Finish the mission on your phone". */
val WATCH_SUPPORTED_MISSIONS: Set<MissionType> = setOf(MissionType.MATH, MissionType.SHAKE)

/**
 * A mission as the watch runs it: the phone's MissionConfig without the phone-only parts
 * (registered codes and photos, stylus). MATH and SHAKE ([WATCH_SUPPORTED_MISSIONS]) use [difficulty]
 * and [count] exactly like the phone; other types show "Finish the mission on your phone".
 */
@Serializable
data class WearMission(
    val type: MissionType,
    val difficulty: MissionDifficulty = MissionDifficulty.MEDIUM,
    /** Meaning depends on [type] (problems, shakes, …); see MissionType. */
    val count: Int = MissionDefaults.defaultCount(type),
) {
    /** The mission as a core:model MissionConfig (for the shared mission generators). */
    fun toMissionConfig(): MissionConfig = MissionConfig(type = type, difficulty = difficulty, count = count)

    companion object {
        /** [config] for the watch; the count is clamped to the editor's range for its type. */
        fun of(config: MissionConfig): WearMission = WearMission(
            type = config.type,
            difficulty = config.difficulty,
            count = config.count.coerceIn(MissionDefaults.countRange(config.type)),
        )
    }
}

@Serializable
data class WearAlarm(
    val id: Long,
    val enabled: Boolean,
    val hour: Int,
    val minute: Int,
    val label: String,
    val repeatSummaryEn: String,
    val repeatSummaryTh: String,
    /** Computed on the phone. Null = not scheduled. */
    val nextOccurrenceAt: Long?,
    val watchMode: WatchRingMode,
    val watchSound: Boolean,
    val vibration: VibrationPattern,
    /** The user may snooze on the watch (SnoozePolicy.canSnooze and no missions required to snooze). */
    val snoozeAllowed: Boolean,
    /** Length of the first snooze (SnoozePolicy.nextDurationMinutes with no snoozes yet). */
    val snoozeMinutes: Int,
    val ringDurationMinutes: Int,
    /** Mission types, in order. Kept for older watch apps; [missionConfigs] has the settings. */
    val missions: List<MissionType>,
    val smartWake: Boolean,
    val smartWakeWindowMinutes: Int,
    /**
     * The next occurrences computed on the phone (holidays, groups, skips, handled rings):
     * ascending, all after the sync time, at most [MAX_UPCOMING_OCCURRENCES] within
     * [UPCOMING_WINDOW_MILLIS]; the first one is [nextOccurrenceAt]. With them the watch keeps
     * ringing a repeating alarm while the phone is out of reach. Empty from older phones (then
     * only [nextOccurrenceAt] is known). Build it with [upcomingForWatch].
     */
    val upcomingOccurrences: List<Long> = emptyList(),
    /** The alarm's missions with their settings, in order (empty from older phones: use [missions]). */
    val missionConfigs: List<WearMission> = emptyList(),
    /** What the phone does when nobody answers within [ringDurationMinutes] (DismissConfig.autoAction). */
    val autoAction: AutoAction = AutoAction.SNOOZE,
    /**
     * SnoozeConfig.enabled. The automatic action may snooze even when [snoozeAllowed] is false
     * (alarms whose missions must be done to snooze by hand). Null from older phones: [snoozeAllowed].
     */
    val snoozeEnabled: Boolean? = null,
    /** SnoozeConfig.maxCount: snoozes per ring, 0 = unlimited. Older phones: the former watch limit, 3. */
    val snoozeMaxCount: Int = LEGACY_SNOOZE_MAX_COUNT,
    /** SnoozeConfig.mode (DECREASING shortens each snooze, HARDER_EACH_TIME raises mission difficulty). */
    val snoozeMode: SnoozeMode = SnoozeMode.FIXED,
    /** SnoozeConfig.decreaseStepMinutes (DECREASING). */
    val snoozeDecreaseStepMinutes: Int = 1,
    /** SnoozeConfig.minDurationMinutes (DECREASING). */
    val snoozeMinDurationMinutes: Int = 1,
) {
    /**
     * The alarm's snooze settings as the phone's SnoozePolicy sees them ([snoozeMinutes] is the
     * base length: SnoozePolicy gives the same lengths with it as with the original setting).
     */
    fun snoozeConfig(): SnoozeConfig = SnoozeConfig(
        enabled = snoozeEnabled ?: snoozeAllowed,
        durationMinutes = snoozeMinutes.coerceAtLeast(1),
        maxCount = snoozeMaxCount.coerceAtLeast(0),
        mode = snoozeMode,
        decreaseStepMinutes = snoozeDecreaseStepMinutes.coerceAtLeast(0),
        minDurationMinutes = snoozeMinDurationMinutes.coerceAtLeast(1),
    )

    /**
     * The phone's automatic action after [ringDurationMinutes] for a ring already snoozed
     * [snoozeCount] times (core:alarm RingReducer): the snooze length in minutes, or null when the
     * ring stops instead (AUTO_DISMISSED: autoAction DISMISS, snoozing off or the limit reached).
     */
    fun autoSnoozeMinutes(snoozeCount: Int): Int? {
        val config = snoozeConfig()
        if (autoAction != AutoAction.SNOOZE || !SnoozePolicy.canSnooze(config, snoozeCount)) return null
        return SnoozePolicy.nextDurationMinutes(config, snoozeCount)
    }

    /**
     * The missions to run for a ring snoozed [snoozeCount] times: [missionConfigs] (types only
     * from older phones), with the difficulty raised per snooze for SnoozeMode.HARDER_EACH_TIME.
     */
    fun missionsFor(snoozeCount: Int): List<WearMission> {
        val base = missionConfigs.ifEmpty { missions.map { WearMission(it) } }
        if (snoozeMode != SnoozeMode.HARDER_EACH_TIME || snoozeCount <= 0) return base
        return base.map { it.copy(difficulty = it.difficulty.raisedBy(snoozeCount)) }
    }

    companion object {
        const val MAX_UPCOMING_OCCURRENCES = 7
        const val UPCOMING_WINDOW_MILLIS = 14L * 24 * 60 * 60 * 1000

        /** The snooze limit the watch applied before phones sent [snoozeMaxCount]. */
        const val LEGACY_SNOOZE_MAX_COUNT = 3

        /**
         * [occurrences] as [upcomingOccurrences]: after [now], within [UPCOMING_WINDOW_MILLIS],
         * ascending, without duplicates, at most [MAX_UPCOMING_OCCURRENCES].
         */
        fun upcomingForWatch(occurrences: Iterable<Long>, now: Long): List<Long> =
            occurrences.asSequence()
                .filter { it > now && it - now <= UPCOMING_WINDOW_MILLIS }
                .distinct()
                .sorted()
                .take(MAX_UPCOMING_OCCURRENCES)
                .toList()
    }
}

@Serializable
data class WearAlarmsPayload(
    val alarms: List<WearAlarm>,
    val next: NextAlarm?,
    val use24h: Boolean,
    /** "en" or "th". */
    val language: String,
    val generatedAt: Long,
)

@Serializable
data class WearAppearancePayload(
    val themeId: ThemeId,
    val paletteId: String,
    val dark: Boolean,
    val colors: PaletteColors,
)

@Serializable
data class WearRingPayload(
    val ringId: String,
    val alarmId: Long,
    val occurrenceAt: Long,
    val kind: RingKind,
    val label: String,
    val startedAt: Long,
    val snoozeAllowed: Boolean,
    val snoozeMinutes: Int,
    /** Mission types, in order. Kept for older watch apps; [missionConfigs] has the settings. */
    val missions: List<MissionType>,
    val vibration: VibrationPattern,
    val watchSound: Boolean,
    /**
     * The ring's missions with their settings, in order, the difficulty already raised for this
     * ring's snoozes (SnoozeMode.HARDER_EACH_TIME). Empty from older phones: use [missions].
     */
    val missionConfigs: List<WearMission> = emptyList(),
    /** Snoozes of this ring so far (the watch's own snooze limit and automatic action count from here). */
    val snoozeCount: Int = 0,
    /**
     * The ring's WatchRingMode (Alarm.watch.mode; a timer ring has the alarm defaults' mode). Null
     * from older phones. A phone that sends it also publishes its timers ([WearPaths.PHONE_TIMERS]),
     * which decides how the watch treats a phone timer ring ([ringsOnWatch]).
     */
    val watchMode: WatchRingMode? = null,
) {
    /** The missions to run: [missionConfigs], or the [missions] types with default settings. */
    fun effectiveMissions(): List<WearMission> = missionConfigs.ifEmpty { missions.map { WearMission(it) } }

    /**
     * Whether the watch rings this phone ring itself: every alarm, nap and test ring; a phone TIMER
     * only when its mode is WATCH_ONLY (the phone stays silent while the watch rings it) or the
     * phone is older ([watchMode] null: it does not publish its timers). Otherwise the phone rings
     * its timer and the watch shows it as ringing under "On phone" with one vibration, so the timer
     * never rings twice.
     */
    fun ringsOnWatch(): Boolean = kind != RingKind.TIMER || watchMode == null || watchMode == WatchRingMode.WATCH_ONLY
}

@Serializable
data class WearRingSnoozed(val ringId: String, val alarmId: Long, val occurrenceAt: Long, val until: Long)

@Serializable
data class WearRingStopped(val ringId: String, val alarmId: Long, val occurrenceAt: Long, val outcome: RingOutcome)

/** Watch → phone snooze/dismiss. [ringId] is null when the watch rang on its own. */
@Serializable
data class WearRingAction(val ringId: String?, val alarmId: Long, val occurrenceAt: Long, val at: Long)

@Serializable
data class WearSmartWakeRequest(val alarmId: Long, val occurrenceAt: Long, val windowStartAt: Long)

@Serializable
data class WearSmartWakeTrigger(val alarmId: Long, val occurrenceAt: Long, val detectedAt: Long, val reason: String)

@Serializable
data class WearToggleAlarm(val alarmId: Long, val enabled: Boolean)

@Serializable
data class WearNapRequest(
    val minutes: Int,
    /**
     * The watch rings this nap, too: it keeps a backup of it and rings when the phone's ring does
     * not reach it. The phone's nap is then never PHONE_ONLY (the alarm defaults on phone and watch),
     * so its RING_STARTED goes to the watch. False from older watches: the alarm defaults' mode.
     */
    val ringOnWatch: Boolean = false,
)

/** [WearPaths.MSG_TEST_VIBRATION]: vibrate once so the user can check the watch gets alarms. */
@Serializable
data class WearTestVibration(
    /** Shown on the watch while it vibrates (already localized by the phone). */
    val label: String = "",
    val vibration: VibrationPattern = VibrationPattern.BASIC,
    /** How long to vibrate; the watch caps it at [MAX_DURATION_MILLIS]. */
    val durationMillis: Long = DEFAULT_DURATION_MILLIS,
    val sentAt: Long = 0L,
) {
    /** [durationMillis] within 1 s .. [MAX_DURATION_MILLIS]. */
    val safeDurationMillis: Long get() = durationMillis.coerceIn(1_000L, MAX_DURATION_MILLIS)

    companion object {
        const val DEFAULT_DURATION_MILLIS = 6_000L
        const val MAX_DURATION_MILLIS = 30_000L
    }
}

object WearCodec {
    fun <T> encode(serializer: KSerializer<T>, value: T): ByteArray =
        ModelJson.encodeToString(serializer, value).encodeToByteArray()

    fun <T> decode(serializer: KSerializer<T>, bytes: ByteArray): T =
        ModelJson.decodeFromString(serializer, bytes.decodeToString())
}
