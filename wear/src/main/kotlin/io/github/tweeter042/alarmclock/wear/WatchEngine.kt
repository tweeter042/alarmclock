package io.github.tweeter042.alarmclock.wear

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.shared.wear.StopwatchSync
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingSnoozed
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeRequest
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeTrigger
import io.github.tweeter042.alarmclock.shared.wear.WearStopwatchPayload
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import io.github.tweeter042.alarmclock.shared.wear.WearTimerAction
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload
import io.github.tweeter042.alarmclock.wear.clock.StopwatchLogic
import io.github.tweeter042.alarmclock.wear.clock.StopwatchState
import io.github.tweeter042.alarmclock.wear.clock.TimerLogic
import io.github.tweeter042.alarmclock.wear.clock.TimerStatus
import io.github.tweeter042.alarmclock.wear.data.LocalNap
import io.github.tweeter042.alarmclock.wear.data.SmartWakeReason
import io.github.tweeter042.alarmclock.wear.data.SmartWakeResult
import io.github.tweeter042.alarmclock.wear.data.SmartWakeSession
import io.github.tweeter042.alarmclock.wear.data.TileFocus
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.data.WatchStore
import io.github.tweeter042.alarmclock.wear.ring.RingBook
import io.github.tweeter042.alarmclock.wear.ring.RingDecisions
import io.github.tweeter042.alarmclock.wear.ring.RingEffect
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.RingPolicy
import io.github.tweeter042.alarmclock.wear.ring.RingResult
import io.github.tweeter042.alarmclock.wear.ring.RingRules
import io.github.tweeter042.alarmclock.wear.ring.RingSpec
import io.github.tweeter042.alarmclock.wear.ring.WatchRing
import io.github.tweeter042.alarmclock.wear.schedule.AlarmRegistrar
import io.github.tweeter042.alarmclock.wear.schedule.SchedulePlanner
import io.github.tweeter042.alarmclock.wear.schedule.SmartWakeTarget
import io.github.tweeter042.alarmclock.wear.schedule.TriggerType
import io.github.tweeter042.alarmclock.wear.schedule.WatchTrigger
import io.github.tweeter042.alarmclock.wear.schedule.hasOccurrence
import io.github.tweeter042.alarmclock.wear.sync.PayloadReducer
import io.github.tweeter042.alarmclock.wear.sync.PhoneLink
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the engine drives outside the state (the Android parts; fakes in tests). */
interface EngineHosts {
    /** Rings changed: start the ring service if something rings, let a running one refresh. */
    fun ringsChanged(book: RingBook)

    /** Begin monitoring a smart-wake window (foreground service). */
    fun startSmartWake(target: SmartWakeTarget)

    /** Refresh the tile, the complication and the ongoing notifications (timers, stopwatch). */
    fun surfacesChanged(state: WatchState)

    /** The phone app's language arrived ("en" / "th"). */
    fun languageChanged(language: String)

    /** "Test vibration on watch": vibrate for a moment and say so on the screen (in [language]); no ring. */
    fun testVibration(test: WearTestVibration, language: String)

    /**
     * Post the notification of ring [seq] (the sounding ring of [book]) again, and bring the ring
     * screen back where Android allows it: the user swiped it away while it rings.
     */
    fun repostRing(book: RingBook, seq: Long) {}
}

/**
 * The watch's alarm engine: the single entry point for everything that changes the watch state
 * (phone data and messages, AlarmManager triggers, buttons, sensors). Each change is decided by the
 * pure parts ([PayloadReducer], [RingDecisions], [SchedulePlanner], [TimerLogic]), stored
 * atomically under one lock together with the AlarmManager plan, and then carried out: alarms
 * registered, due rings started, messages sent to the phone, tile and complication refreshed, and
 * the watch's timers and stopwatch published for the phone when they changed ([publishClocks]).
 */
class WatchEngine(
    private val store: WatchStore,
    private val phone: PhoneLink,
    private val registrar: AlarmRegistrar,
    private val hosts: EngineHosts,
    private val clock: WatchClock,
) {
    private val lock = Mutex()

    val state get() = store.state

    suspend fun current(): WatchState = store.current()

    /** The wall clock (epoch millis). */
    fun now(): Long = clock.now()

    /** Serializes [publishClocks]: the item written last is always the latest state. */
    private val publishLock = Mutex()

    @Volatile private var publishedTimers: WearTimersPayload? = null

    @Volatile private var publishedStopwatch: WearStopwatchPayload? = null

    // --- phone state ---------------------------------------------------------------------------------

    suspend fun applyAlarms(payload: WearAlarmsPayload?) {
        val before = store.current().language
        val after = change("alarms") { state, now ->
            Change(if (payload == null) PayloadReducer.removeAlarms(state, now) else PayloadReducer.applyAlarms(state, payload, now))
        }
        if (payload != null && after.language != before) hosts.languageChanged(after.language)
    }

    suspend fun applyAppearance(payload: WearAppearancePayload?) {
        change("appearance") { state, now -> Change(PayloadReducer.applyAppearance(state, payload, now)) }
    }

    /**
     * PHONE_TIMERS: the phone's own timers for "On phone" (null: removed, watch sync off). An item
     * older than the one the watch has (read back after a newer event) is ignored.
     */
    suspend fun applyPhoneTimers(payload: WearTimersPayload?) {
        change("phone timers") { state, now ->
            val current = state.phoneTimers
            if (payload != null && current != null && payload.updatedAt < current.updatedAt) return@change Change(state)
            Change(state.copy(phoneTimers = payload, phone = state.phone.copy(lastHeardAt = now)))
        }
    }

    /**
     * PHONE_STOPWATCH: the phone's copy of the shared stopwatch, taken over when it is newer (ties
     * go to the phone; [StopwatchSync]) — the screen, the ongoing activity and the item the watch
     * publishes follow as after a change made here.
     */
    suspend fun applyPhoneStopwatch(payload: WearStopwatchPayload) {
        val now = clock.stopwatchNow()
        change("stopwatch from the phone") { state, _ ->
            if (!StopwatchSync.shouldAdopt(StopwatchLogic.toWear(state.stopwatch), payload, remoteIsPhone = true)) return@change Change(state)
            Change(state.copy(stopwatch = StopwatchLogic.fromWear(payload, now)))
        }
    }

    suspend fun recordPhone(reachable: Boolean, name: String?) {
        val now = clock.now()
        var changed = false
        val state = lock.withLock {
            store.update { s ->
                changed = s.phone.reachable != reachable
                s.copy(phone = s.phone.copy(reachable = reachable, checkedAt = now, phoneName = name ?: s.phone.phoneName, lastHeardAt = if (reachable) now else s.phone.lastHeardAt))
            }
        }
        // "On phone" alerts follow the connection (a phone out of reach may have stopped its timer).
        if (changed) runCatching { hosts.surfacesChanged(state) }.onFailure { WatchLog.tile.w("Surface refresh failed", it) }
    }

    suspend fun recordSyncRequest() {
        val now = clock.now()
        lock.withLock { store.update { s -> s.copy(phone = s.phone.copy(lastSyncRequestAt = now)) } }
    }

    // --- phone messages ------------------------------------------------------------------------------

    suspend fun phoneRingStarted(payload: WearRingPayload) {
        change("ring started on the phone") { state, now ->
            val base = if (payload.kind == RingKind.NAP) withoutNapBackup(state, payload.occurrenceAt) else state
            val alarm = if (payload.kind == RingKind.ALARM) base.alarm(payload.alarmId) else null
            ringChange(base, RingDecisions.phoneStarted(base.rings, payload, alarm, now))
        }
    }

    suspend fun phoneRingSnoozed(message: WearRingSnoozed) {
        change("snoozed on the phone") { state, now ->
            val base = if (namesPhoneNap(message.alarmId, message.occurrenceAt)) withoutNapBackup(state, message.occurrenceAt) else state
            ringChange(base, RingDecisions.phoneSnoozed(base.rings, message, now))
        }
    }

    suspend fun phoneRingStopped(message: WearRingStopped) {
        change("stopped on the phone") { state, now ->
            val base = if (namesPhoneNap(message.alarmId, message.occurrenceAt)) withoutNapBackup(state, message.occurrenceAt) else state
            ringChange(base, RingDecisions.phoneStopped(base.rings, message, now))
        }
    }

    /**
     * The phone's ring of the nap the watch keeps a backup of ([LocalNap.phoneNap]) reached the
     * watch: the backup is no longer needed — and its own ring, if it already started (the phone's
     * message came late), gives way to the phone's, so the nap rings once.
     */
    private fun withoutNapBackup(state: WatchState, occurrenceAt: Long): WatchState {
        val nap = state.nap?.takeIf { it.isRungByPhone(occurrenceAt) } ?: return state
        val backup = RingKey.localNap(nap.until)
        return state.copy(nap = null, rings = state.rings.copy(active = state.rings.active.filterNot { it.key == backup }))
    }

    /**
     * Snoozed / stopped name no kind: a phone nap is the ring whose source id is its own time (the
     * phone's engine identifies a nap by when it rings). Anything else leaves the backup alone.
     */
    private fun namesPhoneNap(alarmId: Long, occurrenceAt: Long): Boolean = alarmId != 0L && alarmId == occurrenceAt

    /** SMART_WAKE_START from the phone (the window opened there). */
    fun smartWakeRequested(request: WearSmartWakeRequest) {
        hosts.startSmartWake(SmartWakeTarget(request.alarmId, request.occurrenceAt, request.windowStartAt))
    }

    /**
     * MSG_TEST_VIBRATION: a short vibration and a "Test" screen, no ring and no change to the
     * state. Skipped while an alarm rings here (its vibration must not be cut short by a test).
     */
    suspend fun testVibration(test: WearTestVibration) {
        val state = store.current()
        if (state.rings.anyRinging) {
            WatchLog.ring.i("Test vibration skipped: an alarm is ringing")
            return
        }
        WatchLog.ring.i("Test vibration from the phone")
        runCatching { hosts.testVibration(test, state.language) }.onFailure { WatchLog.ring.w("Test vibration failed", it) }
    }

    // --- AlarmManager --------------------------------------------------------------------------------

    suspend fun triggerFired(type: TriggerType, id: Long, occurrenceAt: Long) {
        when (type) {
            // The window opened: the plan starts monitoring it (see SchedulePlanner.smartWakeNow).
            TriggerType.SMART_WAKE -> reschedule("smart-wake window")
            TriggerType.ALARM -> change("alarm") { state, now ->
                // Any of the alarm's upcoming occurrences; a stale registration for a moved one does not ring.
                val alarm = state.alarm(id)?.takeIf { SchedulePlanner.owns(it) && it.hasOccurrence(occurrenceAt) }
                    ?: return@change Change(state)
                ringChange(state, RingDecisions.startLocal(state.rings, RingKey.alarm(id, occurrenceAt), RingOrigin.SCHEDULE, RingSpec.of(alarm), now))
            }
            TriggerType.SNOOZE -> change("snooze over") { state, now -> ringChange(state, RingDecisions.snoozeDue(state.rings, id, now)) }
            TriggerType.NAP -> change("nap over") { state, now ->
                val nap = state.nap ?: return@change Change(state)
                // Never early: the backup of a phone's nap waits until the phone had its chance.
                if (now < nap.ringsAt - TIMER_EARLY_TOLERANCE_MILLIS) return@change Change(state)
                ringChange(state, RingDecisions.startLocal(state.rings, RingKey.localNap(nap.until), RingOrigin.LOCAL_NAP, NAP_SPEC, now))
            }
            TriggerType.TIMER -> change("timer done") { state, now ->
                val timer = state.timers.firstOrNull { it.id == id && it.status == TimerStatus.RUNNING } ?: return@change Change(state)
                val endAt = timer.endAt ?: return@change Change(state)
                if (endAt > now + TIMER_EARLY_TOLERANCE_MILLIS) return@change Change(state)
                val rung = state.copy(timers = state.timers.map { if (it.id == id) TimerLogic.ring(it) else it })
                ringChange(rung, RingDecisions.startLocal(rung.rings, RingKey.localTimer(id, endAt), RingOrigin.LOCAL_TIMER, TIMER_SPEC, now))
            }
        }
    }

    /** The "kick" alarm: a foreground service may be started now. */
    suspend fun kicked() {
        val state = reschedule("kick")
        hosts.ringsChanged(state.rings)
    }

    /** Boot, app update, clock or time-zone change, app start. */
    suspend fun systemEvent(reason: String) {
        val state = reschedule(reason)
        hosts.ringsChanged(state.rings)
        hosts.languageChanged(state.language)
    }

    suspend fun reschedule(reason: String): WatchState = change(reason) { state, _ -> Change(state) }

    // --- buttons -------------------------------------------------------------------------------------

    suspend fun snooze(seq: Long) {
        change("snoozed on the watch") { state, now -> ringChange(state, RingDecisions.userSnooze(state.rings, seq, now)) }
    }

    /**
     * Dismiss from a notification button: refused for a ring with missions (they cannot be skipped;
     * the ring screen runs them and calls [dismissAfterMissions]).
     */
    suspend fun dismiss(seq: Long) {
        change("dismissed on the watch") { state, now -> ringChange(state, RingDecisions.userDismiss(state.rings, seq, now)) }
    }

    /** Dismiss on the ring screen, once the ring's watch missions (if it has any) are done. */
    suspend fun dismissAfterMissions(seq: Long) {
        change("dismissed on the watch") { state, now -> ringChange(state, RingDecisions.userDismiss(state.rings, seq, now, missionsDone = true)) }
    }

    suspend fun autoTimeout(seq: Long) {
        change("nobody answered") { state, now -> ringChange(state, RingDecisions.autoTimeout(state.rings, seq, now)) }
    }

    /**
     * Ring [seq]'s notification was removed (its delete intent: Wear OS 5 and 6 let the user swipe
     * an ongoing notification away, while the ring keeps vibrating). While that ring still sounds,
     * its notification is posted again with the ring screen ([EngineHosts.repostRing]), so Snooze
     * and Dismiss stay in reach. Once it has ended, snoozed or given way to another ring the removal
     * stands: the app's own removal of the notification never brings it back. Returns whether it
     * was posted again.
     */
    suspend fun ringNotificationRemoved(seq: Long): Boolean {
        val book = store.current().rings
        if (!RingRules.repostsRemovedNotification(book, seq)) return false
        WatchLog.ring.i("Ring notification swiped away while it rings: posting it again")
        runCatching { hosts.repostRing(book, seq) }.onFailure { WatchLog.ring.w("Ring notification not posted again", it) }
        return true
    }

    suspend fun setPendingToggle(alarmId: Long, enabled: Boolean, fromTile: Boolean = false) {
        change("switched on the watch") { state, now ->
            val toggled = PayloadReducer.withPendingToggle(state, alarmId, enabled, now)
            Change(if (fromTile) toggled.copy(tileFocus = TileFocus(alarmId, now)) else toggled)
        }
    }

    suspend fun clearPendingToggle(alarmId: Long) {
        change("switch not delivered") { state, _ -> Change(PayloadReducer.withoutPendingToggle(state, alarmId)) }
    }

    /** Records a tile button press; false when this press was handled already. */
    suspend fun claimTileClick(id: String): Boolean {
        var fresh = false
        lock.withLock {
            store.update { s ->
                fresh = s.tileLastClick != id
                if (fresh) s.copy(tileLastClick = id) else s
            }
        }
        return fresh
    }

    // --- nap -----------------------------------------------------------------------------------------

    /** A nap on the watch itself (the phone was out of reach). Returns when it rings. */
    suspend fun startLocalNap(minutes: Int): Long {
        val state = change("nap on the watch") { state, now ->
            val length = minutes.coerceIn(1, MAX_NAP_MINUTES)
            Change(state.copy(nap = LocalNap(length, now, now + length * 60_000L)))
        }
        return state.nap?.until ?: clock.now()
    }

    /**
     * The phone set the nap the watch asked for: the watch keeps a backup of it, which rings a
     * moment after its end ([LocalNap.ringsAt]) unless the phone's ring of it arrives first (out of
     * range, phone flat or off, watch sync off: the watch still rings, as it said it would).
     */
    suspend fun backUpPhoneNap(minutes: Int) {
        change("nap on the phone") { state, now ->
            val length = minutes.coerceIn(1, MAX_NAP_MINUTES)
            Change(state.copy(nap = LocalNap(length, now, now + length * 60_000L, phoneNap = true)))
        }
    }

    suspend fun cancelLocalNap() {
        change("nap cancelled") { state, _ -> Change(state.copy(nap = null)) }
    }

    // --- timers --------------------------------------------------------------------------------------

    suspend fun startTimer(durationMillis: Long) {
        change("timer started") { state, now ->
            val running = state.timers.filter { it.status != TimerStatus.RINGING }
            if (running.size >= TimerLogic.MAX_TIMERS) return@change Change(state)
            val timer = TimerLogic.create(state.nextTimerId, durationMillis, now)
            Change(
                state.copy(
                    timers = state.timers + timer,
                    nextTimerId = state.nextTimerId + 1,
                    recentTimerMillis = TimerLogic.recent(state.recentTimerMillis, timer.durationMillis),
                ),
            )
        }
    }

    suspend fun pauseTimer(id: Long) = updateTimer(id) { t, now -> TimerLogic.pause(t, now) }

    suspend fun resumeTimer(id: Long) = updateTimer(id) { t, now -> TimerLogic.resume(t, now) }

    /**
     * "+1 minute": a ringing timer runs again for a minute exactly like its ring screen's button
     * (the ring ends); any other timer gets a minute more.
     */
    suspend fun extendTimer(id: Long) {
        change("timer +1 min") { state, now ->
            val ring = timerRing(state, id)
            if (ring != null) return@change ringChange(state, RingDecisions.userSnooze(state.rings, ring.seq, now))
            Change(state.copy(timers = state.timers.map { if (it.id == id) TimerLogic.extend(it, RingDecisions.TIMER_EXTEND_MILLIS, now) else it }))
        }
    }

    /** Stop on a ringing timer, like its ring screen's button: the ring ends and the timer is done. Nothing otherwise. */
    suspend fun stopTimer(id: Long) {
        change("timer stopped") { state, now ->
            val ring = timerRing(state, id) ?: return@change Change(state)
            ringChange(state, RingDecisions.userDismiss(state.rings, ring.seq, now))
        }
    }

    /** Back to its full length, paused (the phone's Reset). A ringing timer is stopped like [stopTimer]. */
    suspend fun resetTimer(id: Long) {
        change("timer reset") { state, now ->
            val ring = timerRing(state, id)
            if (ring != null) return@change ringChange(state, RingDecisions.userDismiss(state.rings, ring.seq, now))
            Change(state.copy(timers = state.timers.map { if (it.id == id) TimerLogic.reset(it) else it }))
        }
    }

    /**
     * MSG_TIMER_COMMAND: the phone's request for watch timer [WearTimerCommand.timerId], carried out
     * through the same engine calls as the watch's own buttons (timer list, ring screen), so the
     * AlarmManager plan, the ring and the ongoing activity stay right; the result is published.
     * Requests that do not apply (unknown timer, pause of a paused one) change nothing.
     */
    suspend fun timerCommand(command: WearTimerCommand) {
        val id = command.timerId
        when (command.action) {
            WearTimerAction.PAUSE -> pauseTimer(id)
            WearTimerAction.RESUME -> resumeTimer(id)
            WearTimerAction.ADD_MINUTE -> extendTimer(id)
            WearTimerAction.RESET -> resetTimer(id)
            WearTimerAction.DELETE -> deleteTimer(id)
            WearTimerAction.STOP -> stopTimer(id)
        }
    }

    private fun timerRing(state: WatchState, timerId: Long): WatchRing? =
        state.rings.active.firstOrNull { it.origin == RingOrigin.LOCAL_TIMER && it.alarmId == timerId && it.ringing }

    suspend fun deleteTimer(id: Long) {
        change("timer removed") { state, now ->
            val ringing = state.rings.active.firstOrNull { it.origin == RingOrigin.LOCAL_TIMER && it.alarmId == id }
            val base = state.copy(timers = state.timers.filterNot { it.id == id })
            if (ringing == null) Change(base) else ringChange(base, RingDecisions.userDismiss(base.rings, ringing.seq, now))
        }
    }

    private suspend fun updateTimer(id: Long, update: (io.github.tweeter042.alarmclock.wear.clock.WatchTimer, Long) -> io.github.tweeter042.alarmclock.wear.clock.WatchTimer) {
        change("timer changed") { state, now -> Change(state.copy(timers = state.timers.map { if (it.id == id) update(it, now) else it })) }
    }

    // --- stopwatch -----------------------------------------------------------------------------------

    suspend fun stopwatch(update: (StopwatchState, io.github.tweeter042.alarmclock.wear.clock.StopwatchNow) -> StopwatchState) {
        val now = clock.stopwatchNow()
        change("stopwatch") { state, _ -> Change(state.copy(stopwatch = update(state.stopwatch, now))) }
    }

    suspend fun stopwatchStart() = stopwatch(StopwatchLogic::start)

    suspend fun stopwatchPause() = stopwatch(StopwatchLogic::pause)

    suspend fun stopwatchLap() = stopwatch(StopwatchLogic::lap)

    suspend fun stopwatchReset() = stopwatch { _, now -> StopwatchLogic.reset(now) }

    // --- smart wake ----------------------------------------------------------------------------------

    /** The smart-wake service began (or resumed) monitoring [target]; false if it should not run. */
    suspend fun smartWakeStarted(target: SmartWakeTarget, heartRate: Boolean): Boolean {
        val now = clock.now()
        var allowed = false
        lock.withLock {
            store.update { s ->
                val alarm = s.alarm(target.alarmId)
                allowed = alarm != null && alarm.enabled && alarm.smartWake && alarm.hasOccurrence(target.occurrenceAt) &&
                    now < target.occurrenceAt && !s.rings.isKnown(RingKey.alarm(target.alarmId, target.occurrenceAt))
                if (!allowed) s else s.copy(smartWake = SmartWakeSession(target.alarmId, target.occurrenceAt, target.windowStartAt, now, now, heartRate))
            }
        }
        return allowed
    }

    /** The service is alive (every epoch). Returns false when the window should end now. */
    suspend fun smartWakeHeartbeat(target: SmartWakeTarget): Boolean {
        val now = clock.now()
        var keepGoing = false
        lock.withLock {
            store.update { s ->
                val alarm = s.alarm(target.alarmId)
                keepGoing = alarm != null && alarm.enabled && alarm.smartWake && alarm.hasOccurrence(target.occurrenceAt) &&
                    now < target.occurrenceAt && !s.rings.isKnown(RingKey.alarm(target.alarmId, target.occurrenceAt))
                val session = s.smartWake
                if (session != null && session.matches(target.alarmId, target.occurrenceAt)) s.copy(smartWake = session.copy(heartbeatAt = now)) else s
            }
        }
        return keepGoing
    }

    /** Light sleep detected: ring on the watch (unless the alarm is phone-only) and tell the phone. */
    suspend fun smartWakeDetected(target: SmartWakeTarget, reason: SmartWakeReason) {
        var tell = false
        change("light sleep") { state, now ->
            val alarm = state.alarm(target.alarmId)?.takeIf { it.enabled && it.hasOccurrence(target.occurrenceAt) }
            val ended = state.copy(smartWake = null, lastSmartWake = SmartWakeResult(target.alarmId, target.occurrenceAt, now, reason))
            if (alarm == null || now >= target.occurrenceAt) return@change Change(ended)
            tell = true
            if (alarm.watchMode == WatchRingMode.PHONE_ONLY) return@change Change(ended)
            ringChange(ended, RingDecisions.startLocal(ended.rings, RingKey.alarm(alarm.id, target.occurrenceAt), RingOrigin.SMART_WAKE, RingSpec.of(alarm), now))
        }
        if (tell) {
            val message = WearSmartWakeTrigger(target.alarmId, target.occurrenceAt, clock.now(), reason.name.lowercase())
            phone.send(WearPaths.MSG_SMART_WAKE_TRIGGER, WearCodec.encode(WearSmartWakeTrigger.serializer(), message))
        }
    }

    /** The window ended without light sleep (alarm time reached, alarm changed). */
    suspend fun smartWakeEnded(target: SmartWakeTarget) {
        change("smart-wake window over") { state, _ ->
            val session = state.smartWake?.takeIf { it.matches(target.alarmId, target.occurrenceAt) }
            val result = state.lastSmartWake?.takeIf { it.alarmId == target.alarmId && it.occurrenceAt == target.occurrenceAt }
                ?: SmartWakeResult(target.alarmId, target.occurrenceAt)
            Change(state.copy(smartWake = if (session != null) null else state.smartWake, lastSmartWake = result))
        }
    }

    // --- the change pipeline -------------------------------------------------------------------------

    /** A new state plus the messages to send once it is stored. */
    private data class Change(val state: WatchState, val tells: List<RingEffect.Tell> = emptyList())

    /** Applies a ring decision: state effects (timers, nap) now, messages after storing. */
    private fun ringChange(state: WatchState, result: RingResult): Change {
        var next = state.copy(rings = result.book)
        val now = clock.now()
        val tells = ArrayList<RingEffect.Tell>()
        result.effects.forEach { effect ->
            when (effect) {
                is RingEffect.Tell -> tells += effect
                is RingEffect.ResetTimer -> next = next.copy(timers = next.timers.filterNot { it.id == effect.timerId })
                is RingEffect.ExtendTimer -> next = next.copy(timers = next.timers.map { if (it.id == effect.timerId) TimerLogic.extend(it, effect.millis, now) else it })
                RingEffect.ClearNap -> next = next.copy(nap = null)
            }
        }
        return Change(next, tells)
    }

    private suspend fun change(reason: String, transform: (WatchState, Long) -> Change): WatchState {
        val now = clock.now()
        var tells: List<RingEffect.Tell> = emptyList()
        var previous: List<WatchTrigger> = emptyList()
        lateinit var plan: io.github.tweeter042.alarmclock.wear.schedule.SchedulePlan
        val state = lock.withLock {
            store.update { current ->
                // A phone nap's backup hours past its time (the watch was off) neither rings nor shows.
                val change = transform(SchedulePlanner.withoutStaleNapBackup(current, now), now)
                tells = change.tells
                val pruned = change.state.copy(rings = RingDecisions.prune(change.state.rings, now))
                plan = SchedulePlanner.plan(pruned, now)
                previous = current.scheduled
                pruned.copy(scheduled = plan.triggers)
            }
        }
        // Stored: carry it out even if the caller goes away now (a closed screen, a finished receiver).
        return withContext(NonCancellable) {
            runCatching { registrar.apply(plan.triggers, previous) }.onFailure { WatchLog.schedule.e("Registering alarms failed ($reason)", it) }
            runCatching { hosts.ringsChanged(state.rings) }.onFailure { WatchLog.ring.e("Ring service not started ($reason)", it) }
            runCatching { hosts.surfacesChanged(state) }.onFailure { WatchLog.tile.w("Surface refresh failed", it) }
            plan.smartWakeNow?.let { target -> runCatching { hosts.startSmartWake(target) } }
            tells.forEach { tell(it.path, it.action) }
            // Rings that are due already (missed while the watch was off, data that arrived late).
            var latest = state
            plan.dueNow.forEach { due ->
                WatchLog.schedule.i("Due now: ${due.identity} ($reason)")
                triggerFired(due.type, due.id, due.occurrenceAt)
                latest = store.current()
            }
            runCatching { publishClocks() }.onFailure { WatchLog.sync.w("Publishing timers failed ($reason)", it) }
            latest
        }
    }

    /**
     * Publishes the watch's timers (WATCH_TIMERS) and stopwatch (WATCH_STOPWATCH) for the phone when
     * they differ from what was published last; the latest stored state, one publish at a time.
     * Each timer keeps the time it last changed. A failed write is tried again with the next change.
     */
    suspend fun publishClocks() = publishLock.withLock {
        val state = store.current()
        val previous = publishedTimers
        val timers = WearTimersPayload.stamped(state.timers.sortedWith(compareBy({ it.createdAt }, { it.id })).map(TimerLogic::toWear), previous, clock.now())
        if (previous == null || previous.timers != timers.timers) {
            if (phone.putData(WearPaths.WATCH_TIMERS, WearCodec.encode(WearTimersPayload.serializer(), timers))) publishedTimers = timers
        }
        val stopwatch = StopwatchLogic.toWear(state.stopwatch)
        if (stopwatch != publishedStopwatch) {
            if (phone.putData(WearPaths.WATCH_STOPWATCH, WearCodec.encode(WearStopwatchPayload.serializer(), stopwatch))) publishedStopwatch = stopwatch
        }
    }

    private suspend fun tell(path: String, action: WearRingAction) {
        val delivered = phone.send(path, WearCodec.encode(WearRingAction.serializer(), action))
        if (!delivered) WatchLog.sync.i("Phone not reached for ${path.substringAfterLast('/')}")
    }

    companion object {
        const val MAX_NAP_MINUTES = 180
        private const val TIMER_EARLY_TOLERANCE_MILLIS = 1_500L

        val NAP_SPEC = RingSpec(label = "", vibration = VibrationPattern.ESCALATING, sound = false, snoozeAllowed = true, snoozeMinutes = 5, ringMinutes = 10)
        val TIMER_SPEC = RingSpec(
            label = "",
            vibration = VibrationPattern.RAPID,
            sound = true,
            snoozeAllowed = true,
            snoozeMinutes = 1,
            ringMinutes = 5,
            policy = RingPolicy.TIMER,
        )
    }
}
