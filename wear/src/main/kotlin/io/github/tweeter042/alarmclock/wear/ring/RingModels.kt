package io.github.tweeter042.alarmclock.wear.ring

import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozePolicy
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearMission
import kotlinx.serialization.Serializable

/**
 * Identifies one ring occurrence. Phone rings are correlated by (kind, alarm id, occurrence) exactly
 * like the phone does; naps and timers set on the watch itself are [local].
 */
@Serializable
data class RingKey(val kind: RingKind, val sourceId: Long, val occurrenceAt: Long, val local: Boolean = false) {
    companion object {
        /** Source id of the nap the watch schedules itself (there is at most one). */
        const val LOCAL_NAP_ID = 0L

        fun alarm(alarmId: Long, occurrenceAt: Long) = RingKey(RingKind.ALARM, alarmId, occurrenceAt)

        fun localNap(until: Long) = RingKey(RingKind.NAP, LOCAL_NAP_ID, until, local = true)

        fun localTimer(timerId: Long, endAt: Long) = RingKey(RingKind.TIMER, timerId, endAt, local = true)
    }
}

/** Why the watch rings. */
@Serializable
enum class RingOrigin {
    /** The watch's own AlarmManager alarm for an occurrence the phone computed. */
    SCHEDULE,

    /** RING_STARTED from the phone. */
    PHONE,

    /** Light sleep detected in the smart-wake window. */
    SMART_WAKE,

    /** Nap set on the watch while the phone was out of reach. */
    LOCAL_NAP,

    /** Countdown timer on the watch. */
    LOCAL_TIMER,

    /**
     * The former "test vibration" ring. No longer created (the test vibration is
     * MSG_TEST_VIBRATION, not a ring); kept so a state stored by an older version still loads, and
     * pruned at once ([RingDecisions.prune]).
     */
    TEST,
}

/**
 * What a ring does when nobody answers within its ring duration, and its snooze rules: the
 * alarm's DismissConfig.autoAction and SnoozeConfig as the phone's engine applies them (the same
 * SnoozePolicy), so the watch on its own does what the phone would.
 */
@Serializable
data class RingPolicy(
    val autoAction: AutoAction = AutoAction.SNOOZE,
    val snooze: SnoozeConfig = SnoozeConfig(),
) {
    /** May the ring be snoozed once more after [snoozeCount] snoozes (limit, snoozing on)? */
    fun canSnooze(snoozeCount: Int): Boolean = SnoozePolicy.canSnooze(snooze, snoozeCount)

    /** Length of the next snooze after [snoozeCount] snoozes (shorter each time with DECREASING). */
    fun snoozeMinutes(snoozeCount: Int): Int = SnoozePolicy.nextDurationMinutes(snooze, snoozeCount)

    /**
     * The automatic action for a ring snoozed [snoozeCount] times so far: the snooze length, or
     * null when the ring stops instead (autoAction DISMISS, snoozing off or the limit reached).
     */
    fun autoSnoozeMinutes(snoozeCount: Int): Int? =
        if (autoAction == AutoAction.SNOOZE && canSnooze(snoozeCount)) snoozeMinutes(snoozeCount) else null

    companion object {
        /** The synced alarm's settings (WearAlarm.autoSnoozeMinutes gives the same answers). */
        fun of(alarm: WearAlarm) = RingPolicy(alarm.autoAction, alarm.snoozeConfig())

        /** A watch timer: "+1 min" whenever asked, and it goes quiet when nobody answers. */
        val TIMER = RingPolicy(AutoAction.DISMISS, SnoozeConfig(enabled = true, durationMinutes = 1, maxCount = 0))

        /**
         * A ring whose alarm settings the watch does not have (a phone nap, calendar or location
         * alarm): snoozes itself like the phone's defaults, at most [WearAlarm.LEGACY_SNOOZE_MAX_COUNT] times.
         */
        fun unknown(snoozeAllowed: Boolean, snoozeMinutes: Int) = RingPolicy(
            autoAction = AutoAction.SNOOZE,
            snooze = SnoozeConfig(enabled = snoozeAllowed, durationMinutes = snoozeMinutes.coerceAtLeast(1), maxCount = WearAlarm.LEGACY_SNOOZE_MAX_COUNT),
        )
    }
}

@Serializable
enum class RingPhase { RINGING, SNOOZED }

/** Who snoozed a ring (decides how a RING_STARTED from the phone during the snooze is read). */
@Serializable
enum class SnoozedBy { WATCH, PHONE, AUTO }

/** How a ring behaves; from the phone's ring payload or the synced alarm. */
data class RingSpec(
    val label: String,
    val missions: List<MissionType> = emptyList(),
    val vibration: VibrationPattern = VibrationPattern.BASIC,
    val sound: Boolean = false,
    val snoozeAllowed: Boolean = true,
    val snoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val ringMinutes: Int = DEFAULT_RING_MINUTES,
    /** The missions with their settings ([WatchRing.missionSettings]); empty = [missions] with defaults. */
    val missionSettings: List<WearMission> = emptyList(),
    /** Snoozes [missionSettings] were set for ([WatchRing.missionSnoozes]). */
    val missionSnoozes: Int = 0,
    /** Snoozes of the ring so far (a phone ring may arrive already snoozed). */
    val snoozeCount: Int = 0,
    val policy: RingPolicy = RingPolicy.unknown(snoozeAllowed, snoozeMinutes),
) {
    companion object {
        const val DEFAULT_SNOOZE_MINUTES = 5
        const val DEFAULT_RING_MINUTES = 10

        /** The watch's own ring of [alarm] (its schedule, smart wake): missions and rules as synced. */
        fun of(alarm: WearAlarm) = RingSpec(
            label = alarm.label,
            missions = alarm.missions,
            vibration = alarm.vibration,
            sound = alarm.watchSound,
            snoozeAllowed = alarm.snoozeAllowed,
            snoozeMinutes = alarm.snoozeMinutes.coerceAtLeast(1),
            ringMinutes = alarm.ringDurationMinutes.coerceAtLeast(1),
            missionSettings = alarm.missionConfigs,
            missionSnoozes = 0,
            policy = RingPolicy.of(alarm),
        )
    }
}

/** A ring on the watch: ringing now, or snoozed until [snoozedUntil]. */
@Serializable
data class WatchRing(
    /** Watch-local sequence number (stable id for notifications and AlarmManager). */
    val seq: Long,
    val key: RingKey,
    /** The phone's ring id once known (null while the watch rings on its own). */
    val ringId: String? = null,
    val origin: RingOrigin,
    val label: String = "",
    val missions: List<MissionType> = emptyList(),
    val vibration: VibrationPattern = VibrationPattern.BASIC,
    val sound: Boolean = false,
    val snoozeAllowed: Boolean = true,
    val snoozeMinutes: Int = RingSpec.DEFAULT_SNOOZE_MINUTES,
    val ringMinutes: Int = RingSpec.DEFAULT_RING_MINUTES,
    /** When ringing (re)started. */
    val startedAt: Long,
    val phase: RingPhase = RingPhase.RINGING,
    val snoozedUntil: Long? = null,
    val snoozedAt: Long? = null,
    val snoozedBy: SnoozedBy? = null,
    val snoozeCount: Int = 0,
    /** Snoozes the watch did by itself because nobody answered. */
    val autoSnoozes: Int = 0,
    /**
     * The missions with their settings (type, difficulty, count) as synced for [missionSnoozes]
     * snoozes; empty from older phones (then [missions] with MissionDefaults). Use
     * [RingRules.missions], which raises the difficulty for later snoozes when the alarm says so.
     */
    val missionSettings: List<WearMission> = emptyList(),
    /** How many snoozes [missionSettings] already account for (a phone ring's are raised already). */
    val missionSnoozes: Int = 0,
    /** Automatic action and snooze rules; null for rings stored by older versions (former rule). */
    val policy: RingPolicy? = null,
) {
    val ringing: Boolean get() = phase == RingPhase.RINGING
    val alarmId: Long get() = key.sourceId
    val occurrenceAt: Long get() = key.occurrenceAt
}

@Serializable
enum class HandledBy {
    /** Dismissed on the watch. */
    WATCH_DISMISS,

    /** The phone reported the ring stopped (dismissed there, missions done, cancelled). */
    PHONE_STOP,

    /** Nobody answered; the watch went quiet by itself. */
    AUTO_SILENCE,
}

/** An occurrence that is over on the watch; it must not ring again from the local schedule. */
@Serializable
data class HandledRing(val key: RingKey, val by: HandledBy, val at: Long, val ringId: String? = null)

/** All rings the watch knows about. */
@Serializable
data class RingBook(
    val active: List<WatchRing> = emptyList(),
    val handled: List<HandledRing> = emptyList(),
    val nextSeq: Long = 1L,
) {
    /** The ring the screen shows and the wrist feels: the oldest ringing one (later ones queue). */
    val sounding: WatchRing? get() = active.filter { it.ringing }.minWithOrNull(compareBy({ it.startedAt }, { it.seq }))

    val anyRinging: Boolean get() = active.any { it.ringing }

    fun bySeq(seq: Long): WatchRing? = active.firstOrNull { it.seq == seq }

    fun isHandled(key: RingKey): Boolean = handled.any { it.key == key }

    fun isKnown(key: RingKey): Boolean = isHandled(key) || active.any { it.key == key }
}
