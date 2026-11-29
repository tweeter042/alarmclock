package io.github.tweeter042.alarmclock.wear.data

import io.github.tweeter042.alarmclock.shared.wear.WearAlarm
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload
import io.github.tweeter042.alarmclock.wear.clock.StopwatchState
import io.github.tweeter042.alarmclock.wear.clock.WatchTimer
import io.github.tweeter042.alarmclock.wear.ring.RingBook
import io.github.tweeter042.alarmclock.wear.schedule.WatchTrigger
import kotlinx.serialization.Serializable

/**
 * Everything the watch app remembers, as one JSON document in device-protected storage (the ring
 * path works before the first unlock after a reboot).
 *
 * The phone owns the alarms: [alarms] is the last ALARMS item exactly as it arrived (next
 * occurrences computed on the phone). Rings, naps, timers and the stopwatch are the watch's own;
 * [phoneTimers] are the phone's (shown under "On phone"), and the stopwatch is shared with the
 * phone (the newer one wins).
 */
@Serializable
data class WatchState(
    /** Last ALARMS item from the phone. Null = never synced, or the phone turned watch sync off. */
    val alarms: WearAlarmsPayload? = null,
    /** When [alarms] arrived on the watch (epoch millis). */
    val alarmsReceivedAt: Long? = null,
    /** Last APPEARANCE item. Null = the app's default palette. */
    val appearance: WearAppearancePayload? = null,
    /** Alarm switches flipped on the watch that the phone has not confirmed yet (optimistic UI). */
    val pendingToggles: List<PendingToggle> = emptyList(),
    /** Rings on the watch (ringing or snoozed) and recently handled occurrences. */
    val rings: RingBook = RingBook(),
    /**
     * The nap the watch rings itself: its own (the phone was out of reach), or its backup of the
     * phone's nap the watch asked for ([LocalNap.phoneNap]).
     */
    val nap: LocalNap? = null,
    val timers: List<WatchTimer> = emptyList(),
    val nextTimerId: Long = 1L,
    /** Durations of recently started timers, newest first (quick restart). */
    val recentTimerMillis: List<Long> = emptyList(),
    val stopwatch: StopwatchState = StopwatchState(),
    /**
     * The phone's own timers (PHONE_TIMERS) as it last published them. Null = it publishes none
     * (watch sync off, or an older phone app).
     */
    val phoneTimers: WearTimersPayload? = null,
    /** The smart-wake window being monitored right now. */
    val smartWake: SmartWakeSession? = null,
    /** Result of the last smart-wake window (shown on the info screen). */
    val lastSmartWake: SmartWakeResult? = null,
    /** What is registered with AlarmManager (so stale registrations can be cancelled). */
    val scheduled: List<WatchTrigger> = emptyList(),
    val phone: PhoneContact = PhoneContact(),
    /** The alarm the tile last switched, so the tile keeps showing it (and can switch it back). */
    val tileFocus: TileFocus? = null,
    /** Id of the last tile button press handled (a re-sent request must not act twice). */
    val tileLastClick: String? = null,
) {
    /** "en" or "th": the phone app's language (English until the first sync). */
    val language: String get() = alarms?.language?.takeIf { it == LANGUAGE_THAI } ?: LANGUAGE_ENGLISH

    val use24h: Boolean get() = alarms?.use24h ?: true

    fun alarm(id: Long): WearAlarm? = alarms?.alarms?.firstOrNull { it.id == id }

    /**
     * The phone answers: the "On phone" timers count down and take requests. False once a check
     * found it out of reach (unknown counts as connected: the timers item just came from it).
     */
    val phoneConnected: Boolean get() = phone.reachable != false

    companion object {
        const val LANGUAGE_ENGLISH = "en"
        const val LANGUAGE_THAI = "th"
    }
}

/** An alarm switched on the watch; shown as switched until the phone's next ALARMS item confirms it. */
@Serializable
data class PendingToggle(val alarmId: Long, val enabled: Boolean, val requestedAt: Long)

/** A nap the watch rings itself at [until] ([ringsAt] for a [phoneNap]). */
@Serializable
data class LocalNap(
    val minutes: Int,
    val startedAt: Long,
    val until: Long,
    /**
     * The phone set this nap (the watch asked) and rings it; the watch keeps it as a backup that
     * rings only when the phone's ring of it did not reach the watch by [ringsAt] (out of range,
     * phone flat or off, watch sync off). False: the watch's own nap (the phone was out of reach).
     */
    val phoneNap: Boolean = false,
) {
    /** When the watch rings it itself: at [until], a little later for a [phoneNap] (the phone's RING_STARTED comes first). */
    val ringsAt: Long get() = if (phoneNap) until + PHONE_NAP_GRACE_MILLIS else until

    /** A phone ring of a nap at [occurrenceAt] is this [phoneNap] (the phone timed it from its own clock). */
    fun isRungByPhone(occurrenceAt: Long): Boolean = phoneNap && kotlin.math.abs(occurrenceAt - until) <= PHONE_NAP_MATCH_MILLIS

    companion object {
        /** How long after its end a [phoneNap] waits for the phone's ring before ringing by itself. */
        const val PHONE_NAP_GRACE_MILLIS = 90_000L

        /** The phone's nap ends within this much of the watch's [until] (request time, clocks). */
        const val PHONE_NAP_MATCH_MILLIS = 2 * 60_000L
    }
}

/** What the watch knows about the phone connection. */
@Serializable
data class PhoneContact(
    /** Result of the last reachability check (null = not checked yet). */
    val reachable: Boolean? = null,
    val checkedAt: Long? = null,
    /** Last time a message or data item arrived from the phone. */
    val lastHeardAt: Long? = null,
    val phoneName: String? = null,
    val lastSyncRequestAt: Long? = null,
)

@Serializable
data class TileFocus(val alarmId: Long, val at: Long)

@Serializable
data class SmartWakeSession(
    val alarmId: Long,
    val occurrenceAt: Long,
    val windowStartAt: Long,
    val startedAt: Long,
    /** Updated every 30-s epoch; a session without a recent heartbeat is stale (process died). */
    val heartbeatAt: Long,
    val heartRate: Boolean = false,
) {
    fun matches(alarmId: Long, occurrenceAt: Long): Boolean = this.alarmId == alarmId && this.occurrenceAt == occurrenceAt

    fun isAlive(now: Long): Boolean = now - heartbeatAt <= STALE_AFTER_MILLIS

    companion object {
        const val STALE_AFTER_MILLIS = 3 * 60_000L
    }
}

@Serializable
enum class SmartWakeReason { MOVEMENT, HEART_RATE }

@Serializable
data class SmartWakeResult(
    val alarmId: Long,
    val occurrenceAt: Long,
    /** When light sleep was detected; null = no light sleep, the alarm rang at its time. */
    val triggeredAt: Long? = null,
    val reason: SmartWakeReason? = null,
)
