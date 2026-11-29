package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.guarded
import io.github.tweeter042.alarmclock.feature.connected.internal.guardedRun
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearNapRequest
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingAction
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeTrigger
import io.github.tweeter042.alarmclock.shared.wear.WearToggleAlarm
import kotlinx.coroutines.flow.first
import kotlinx.serialization.KSerializer

/**
 * Executes watch → phone messages ([WatchMessages] decides, the engine acts):
 * WATCH_SNOOZE / WATCH_DISMISS → engine.snooze / engine.dismiss(DISMISSED_ON_WATCH),
 * SMART_WAKE_TRIGGER → engine.triggerNow, REQUEST_SYNC → push everything, TOGGLE_ALARM →
 * alarms.setEnabled, NAP → engine.startNap. Unknown or malformed messages are ignored.
 */
internal class WatchMessageHandler(
    private val engine: () -> AlarmEngine?,
    private val alarms: AlarmRepository,
    private val syncEverything: suspend () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ringWaitMillis: Long = RING_WAIT_MILLIS,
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
            WearPaths.MSG_WATCH_RINGING -> WatchDecision.Ignore("watch ringing (informational)")
            else -> WatchDecision.Ignore("unknown path")
        } ?: WatchDecision.Ignore("malformed message")
        execute(decision)
    }

    private suspend fun ringAction(action: WearRingAction, dismiss: Boolean): WatchDecision {
        val engine = engine() ?: return WatchDecision.Ignore("no engine")
        var decision = WatchMessages.ringAction(action, dismiss, engine.activeRing.value, nextOccurrence(engine, action.alarmId), clock(), waited = false)
        if (decision is WatchDecision.WaitForRing) {
            // The watch rang a few seconds before the phone: wait for the phone's ring of this occurrence.
            guarded(ConnLog.WEAR, "Waiting for the phone ring", ringWaitMillis) {
                engine.activeRing.first { ring ->
                    ring != null && ((action.ringId != null && ring.ringId == action.ringId) ||
                        (ring.sourceId == action.alarmId && ring.occurrenceAt == action.occurrenceAt))
                }
            }
            decision = WatchMessages.ringAction(action, dismiss, engine.activeRing.value, nextOccurrence(engine, action.alarmId), clock(), waited = true)
        }
        return decision
    }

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
                engine.startNap(decision.minutes)
            }
            WatchDecision.Sync -> guardedRun(ConnLog.WEAR, "Sync for the watch", SYNC_TIMEOUT_MILLIS) { syncEverything() }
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
