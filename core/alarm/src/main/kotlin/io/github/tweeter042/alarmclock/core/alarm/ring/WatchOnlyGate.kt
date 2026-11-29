package io.github.tweeter042.alarmclock.core.alarm.ring

import io.github.tweeter042.alarmclock.core.alarm.EngineClock
import io.github.tweeter042.alarmclock.core.alarm.EngineLog
import io.github.tweeter042.alarmclock.core.alarm.internal.guardedOrNull
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

/**
 * When the phone stays silent for a WATCH_ONLY ring (pure; unit tested). The phone only keeps
 * quiet while the watch rings; whenever that is not known, it rings — the user is never left
 * without an alarm.
 *
 * - A bridge that confirms ringing (WearBridge.confirmsRinging): silent until the watch reports
 *   this ring ringing. Without a report within [CONFIRM_WINDOW_MILLIS] of the ring start the phone
 *   rings; with one, it stays silent until [SILENT_WINDOW_MILLIS] after the start.
 * - Any other bridge: silent until [SILENT_WINDOW_MILLIS] after the start.
 * Snoozing or dismissing on the watch ends the ring, and with it the silence, earlier.
 */
internal object WatchOnlyPolicy {
    /** The longest the phone stays silent, counted from the ring (re)start. */
    const val SILENT_WINDOW_MILLIS = 60_000L

    /** A confirming bridge must hear from the watch within this time of the ring (re)start. */
    const val CONFIRM_WINDOW_MILLIS = 15_000L

    /**
     * A report received this long before the ring (re)started still counts: the watch's own
     * schedule (or snooze) can fire a moment before the phone's. Reports of an earlier session of
     * the same ring are older (a snooze lasts at least a minute).
     */
    const val EARLY_REPORT_MILLIS = 10_000L

    /** True if a report received at [reportedAt] confirms the session that started at [startedAt]. */
    fun confirms(reportedAt: Long?, startedAt: Long): Boolean = reportedAt != null && reportedAt >= startedAt - EARLY_REPORT_MILLIS

    /**
     * Until when the phone stays silent, given what is known at [now]; null = ring now.
     *
     * @param confirming the bridge confirms ringing.
     * @param reportedAt when the watch last reported this ring ringing (engine clock), if ever.
     */
    fun silentUntil(startedAt: Long, now: Long, confirming: Boolean, reportedAt: Long?): Long? {
        val windowEnd = startedAt + SILENT_WINDOW_MILLIS
        if (now >= windowEnd) return null
        if (!confirming || confirms(reportedAt, startedAt)) return windowEnd
        val confirmBy = startedAt + CONFIRM_WINDOW_MILLIS
        return confirmBy.takeIf { now < it }
    }
}

/**
 * The rings the watch reported ringing (WearBridge.watchRinging), by ring id with the engine-clock
 * time of the latest report. Collected for the whole process lifetime once a confirming bridge is
 * known, so a report that arrives before the phone's ring session starts is not lost.
 */
internal class WatchConfirmations(private val clock: EngineClock, private val scope: CoroutineScope) {
    private val log = EngineLog.ring
    private val reports = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val collecting = AtomicBoolean(false)

    /** Starts collecting [wear]'s reports if it confirms ringing (idempotent). */
    fun start(wear: WearBridge?) {
        if (wear == null || !wear.confirmsRingingSafely() || !collecting.compareAndSet(false, true)) return
        scope.launch {
            try {
                // flow { … }: a bridge that throws while handing out its flow is retried as well.
                flow { emitAll(wear.watchRinging()) }
                    .retryWhen { cause, attempt ->
                        log.w("Watch ringing reports failed; retrying", cause)
                        delay((1_000L shl attempt.coerceAtMost(6).toInt()).coerceAtMost(60_000L))
                        true
                    }
                    .collect { ringId -> record(ringId) }
            } finally {
                // The flow ended (or the engine stopped): a later ring may start it again.
                collecting.set(false)
            }
        }
    }

    fun record(ringId: String) {
        if (ringId.isBlank()) return
        val now = clock.now()
        reports.update { current -> current.filterValues { now - it < KEEP_MILLIS } + (ringId to now) }
    }

    fun reportedAt(ringId: String): Long? = reports.value[ringId]

    /** Suspends until [ringId] is reported ringing at or after [since]. */
    suspend fun awaitReport(ringId: String, since: Long) {
        reports.first { (it[ringId] ?: Long.MIN_VALUE) >= since }
    }

    private companion object {
        const val KEEP_MILLIS = 10 * 60_000L
    }
}

/** A misbehaving bridge counts as "does not confirm" (the safe side: the 60 s window). */
internal fun WearBridge.confirmsRingingSafely(): Boolean = try {
    confirmsRinging
} catch (t: Throwable) {
    false
}

/**
 * Holds a WATCH_ONLY ring silent while [WatchOnlyPolicy] says so. Fails open: no bridge, watch sync
 * switched off, no nearby watch, a bridge that cannot answer within [LOOKUP_TIMEOUT_MILLIS], or any
 * error → the phone rings.
 */
internal class WatchOnlyGate(
    private val clock: EngineClock,
    private val confirmations: WatchConfirmations,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val log = EngineLog.audio

    /**
     * Suspends while the phone must stay silent for [ring]; [onSilent] reports when the silence
     * starts (true) and ends (false, not called if the caller is cancelled meanwhile).
     *
     * @param watchSync settings.watch.syncEnabled. While it is off the bridge tells no watch about
     *   the ring (and the watch has no alarms of its own), so nothing can ring there: the phone rings.
     */
    suspend fun hold(ring: ActiveRing, wear: WearBridge?, watchSync: Boolean = true, onSilent: (Boolean) -> Unit) {
        if (ring.alarm.watch.mode != WatchRingMode.WATCH_ONLY || wear == null || !watchSync) return
        if (clock.now() - ring.startedAt >= WatchOnlyPolicy.SILENT_WINDOW_MILLIS) return
        var silent = false
        try {
            val confirming = wear.confirmsRingingSafely()
            if (confirming) confirmations.start(wear)
            val nodes = withContext(io) { guardedOrNull("Finding the watch", LOOKUP_TIMEOUT_MILLIS, log) { wear.refreshNodes() } }
            if (nodes == null || nodes.none { it.nearby }) return

            fun reportedAt(): Long? = if (confirming) confirmations.reportedAt(ring.ringId) else null
            var until = WatchOnlyPolicy.silentUntil(ring.startedAt, clock.now(), confirming, reportedAt()) ?: return
            log.i(if (confirming) "Watch nearby: phone silent while the watch confirms (WATCH_ONLY)" else "Watch nearby: phone silent (WATCH_ONLY)")
            silent = true
            onSilent(true)
            while (true) {
                // Deadlines follow the engine clock (re-checked every second); a report ends the wait at once.
                val wait = (until - clock.now()).coerceIn(1L, TICK_MILLIS)
                if (confirming && !WatchOnlyPolicy.confirms(reportedAt(), ring.startedAt)) {
                    withTimeoutOrNull(wait) { confirmations.awaitReport(ring.ringId, ring.startedAt - WatchOnlyPolicy.EARLY_REPORT_MILLIS) }
                } else {
                    delay(wait)
                }
                until = WatchOnlyPolicy.silentUntil(ring.startedAt, clock.now(), confirming, reportedAt()) ?: break
            }
            if (confirming && !WatchOnlyPolicy.confirms(reportedAt(), ring.startedAt)) {
                log.w("The watch did not confirm the ring; the phone rings (WATCH_ONLY)")
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            log.e("WATCH_ONLY wait failed; the phone rings", t)
        }
        if (silent) onSilent(false)
    }

    private companion object {
        const val LOOKUP_TIMEOUT_MILLIS = 3_000L
        const val TICK_MILLIS = 1_000L
    }
}
