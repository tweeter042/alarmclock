package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.guarded
import io.github.tweeter042.alarmclock.feature.connected.internal.guardedRun
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearNapRequest
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeTrigger
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
import io.github.tweeter042.alarmclock.shared.wear.WearToggleAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer

/**
 * Executes watch → phone messages ([WatchMessages] decides, the engine acts):
 * WATCH_SNOOZE / WATCH_DISMISS → engine.snooze / engine.dismiss(DISMISSED_ON_WATCH),
 * WATCH_RINGING → [reportRinging] (the bridge's watchRinging(), which keeps a WATCH_ONLY phone ring
 * silent), SMART_WAKE_TRIGGER → engine.triggerNow, REQUEST_SYNC → push everything, TOGGLE_ALARM →
 * alarms.setEnabled, NAP → engine.startNap (never phone-only when the watch rings it too:
 * [WatchMessages.napTemplate]), TIMER_COMMAND → [timerAction] (PhoneClockSync: the
 * timer screen's code, nothing while watch sync is off). Unknown or malformed messages are ignored.
 *
 * @param scope where a ringing report waits for the phone ring it belongs to, so the listener
 *   service returns at once (a snooze or dismiss right after it is not held up).
 */
internal class WatchMessageHandler(
    private val engine: () -> AlarmEngine?,
    private val alarms: AlarmRepository,
    private val syncEverything: suspend () -> Unit,
    private val reportRinging: (String) -> Unit,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ringWaitMillis: Long = RING_WAIT_MILLIS,
    /** The user's defaults for new alarms (a nap's settings; null: unknown, the engine reads them). */
    private val alarmDefaults: suspend () -> Alarm? = { null },
    private val timerAction: suspend (timerId: Long, action: RemoteTimerAction) -> Boolean = { _, _ -> false },
) {

    suspend fun handle(path: String, data: ByteArray) {
        val decision = when (path) {
            WearPaths.MSG_WATCH_SNOOZE -> decode(WearRingAction.serializer(), data)?.let { ringAction(it, dismiss = false) }
            WearPaths.MSG_WATCH_DISMISS -> decode(WearRingAction.serializer(), data)?.let { ringAction(it, dismiss = true) }
            WearPaths.MSG_SMART_WAKE_TRIGGER -> decode(WearSmartWakeTrigger.serializer(), data)?.let { smartWake(it) }
            WearPaths.MSG_REQUEST_SYNC -> WatchDecision.Sync
            WearPaths.MSG_TOGGLE_ALARM -> decode(WearToggleAlarm.serializer(), data)?.let { request ->
                WatchMessages.toggle(request, guarded(ConnLog.WEAR, "Loading the alarm", READ_TIMEOUT_MILLIS) { alarms.getAlarm(request.alarmId) })
            }
            WearPaths.MSG_NAP -> decode(WearNapRequest.serializer(), data)?.let(WatchMessages::nap)
            WearPaths.MSG_WATCH_RINGING -> decode(WearRingAction.serializer(), data)?.let { ringing(it) }
            WearPaths.MSG_TIMER_COMMAND -> decode(WearTimerCommand.serializer(), data)?.let(WatchMessages::timerCommand)
            else -> WatchDecision.Ignore("unknown path")
        } ?: WatchDecision.Ignore("malformed message")
        execute(decision)
    }

    private suspend fun ringAction(action: WearRingAction, dismiss: Boolean): WatchDecision {
        val engine = engine() ?: return WatchDecision.Ignore("no engine")
        var decision = WatchMessages.ringAction(action, dismiss, rings(engine), nextOccurrence(engine, action.alarmId), clock(), waited = false)
        if (decision is WatchDecision.WaitForRing) {
            // The watch rang a few seconds before the phone: wait for the phone's ring of this occurrence.
            guarded(ConnLog.WEAR, "Waiting for the phone ring", ringWaitMillis) {
                engine.observeRings().first { rings -> WatchMessages.matching(action, rings) != null }
            }
            decision = WatchMessages.ringAction(action, dismiss, rings(engine), nextOccurrence(engine, action.alarmId), clock(), waited = true)
        }
        return decision
    }

    /**
     * WATCH_RINGING. A report without the phone's ring id whose ring has not started yet waits for
     * it in [scope] (up to [ringWaitMillis]) and is reported then; nothing waits here.
     */
    private suspend fun ringing(action: WearRingAction): WatchDecision {
        val engine = engine() ?: return WatchMessages.ringing(action, emptyList(), clock(), waited = true)
        val decision = WatchMessages.ringing(action, rings(engine), clock(), waited = false)
        if (decision !is WatchDecision.WaitForRing) return decision
        scope.launch {
            val matching = guarded(ConnLog.WEAR, "Waiting for the phone ring", ringWaitMillis) {
                engine.observeRings().first { rings -> WatchMessages.ringing(action, rings, clock(), waited = true) is WatchDecision.Ringing }
            }
            execute(WatchMessages.ringing(action, matching.orEmpty(), clock(), waited = true))
        }
        return WatchDecision.Ignore("waiting for the phone ring")
    }

    private suspend fun rings(engine: AlarmEngine): List<ActiveRing> =
        guarded(ConnLog.WEAR, "Reading rings", READ_TIMEOUT_MILLIS) { engine.observeRings().first() } ?: listOfNotNull(engine.activeRing.value)

    private suspend fun smartWake(trigger: WearSmartWakeTrigger): WatchDecision {
        val engine = engine() ?: return WatchDecision.Ignore("no engine")
        val alarm = guarded(ConnLog.WEAR, "Loading the alarm", READ_TIMEOUT_MILLIS) { alarms.getAlarm(trigger.alarmId) }
        return WatchMessages.smartWake(trigger, alarm, engine.activeRing.value, nextOccurrence(engine, trigger.alarmId), clock())
    }

    private suspend fun nextOccurrence(engine: AlarmEngine, alarmId: Long): Long? =
        guarded(ConnLog.WEAR, "Next occurrence", READ_TIMEOUT_MILLIS) { Holder(engine.nextOccurrenceOf(alarmId)) }?.value

    private class Holder(val value: Long?)

    private suspend fun execute(decision: WatchDecision) {
        val engine = engine()
        val ok = when (decision) {
            is WatchDecision.Snooze -> engine != null && guarded(ConnLog.WEAR, "Snooze from the watch", ACTION_TIMEOUT_MILLIS) { engine.snooze(decision.ringId) } == true
            is WatchDecision.Dismiss -> engine != null && guardedRun(ConnLog.WEAR, "Dismiss from the watch", ACTION_TIMEOUT_MILLIS) {
                engine.dismiss(decision.ringId, RingOutcome.DISMISSED_ON_WATCH)
            }
            is WatchDecision.DismissUpcoming -> engine != null && guardedRun(ConnLog.WEAR, "Dismiss in advance from the watch", ACTION_TIMEOUT_MILLIS) {
                engine.dismissUpcoming(decision.alarmId)
            }
            is WatchDecision.SmartWake -> engine != null && guardedRun(ConnLog.WEAR, "Smart wake", ACTION_TIMEOUT_MILLIS) {
                val alarm = alarms.getAlarm(decision.alarmId) ?: return@guardedRun
                engine.triggerNow(RingKind.ALARM, alarm.id, alarm)
            }
            is WatchDecision.SetEnabled -> guardedRun(ConnLog.WEAR, "Alarm switch from the watch", ACTION_TIMEOUT_MILLIS) {
                alarms.setEnabled(decision.alarmId, decision.enabled)
            }
            is WatchDecision.StartNap -> engine != null && guardedRun(ConnLog.WEAR, "Nap from the watch", ACTION_TIMEOUT_MILLIS) {
                val defaults = if (decision.ringOnWatch) alarmDefaults() else null
                engine.startNap(decision.minutes, WatchMessages.napTemplate(decision.ringOnWatch, defaults))
            }
            WatchDecision.Sync -> guardedRun(ConnLog.WEAR, "Sync for the watch", SYNC_TIMEOUT_MILLIS) { syncEverything() }
            is WatchDecision.TimerAction -> guarded(ConnLog.WEAR, "Timer request from the watch", ACTION_TIMEOUT_MILLIS) {
                timerAction(decision.timerId, decision.action)
            } == true
            is WatchDecision.Ringing -> {
                reportRinging(decision.ringId)
                true
            }
            is WatchDecision.WaitForRing -> false
            is WatchDecision.Ignore -> {
                ConnLog.i(ConnLog.WEAR, "Watch message ignored: ${decision.reason}")
                return
            }
        }
        ConnLog.i(ConnLog.WEAR, "Watch message ${decision.javaClass.simpleName}: ${if (ok) "done" else "not done"}")
    }

    private fun <T> decode(serializer: KSerializer<T>, data: ByteArray): T? =
        runCatching { WearCodec.decode(serializer, data) }.getOrElse {
            ConnLog.w(ConnLog.WEAR, "Malformed watch message", it)
            null
        }

    internal companion object {
        const val RING_WAIT_MILLIS = 20_000L
        const val READ_TIMEOUT_MILLIS = 3_000L
        const val ACTION_TIMEOUT_MILLIS = 8_000L
        const val SYNC_TIMEOUT_MILLIS = 12_000L
    }
}
