package io.github.tweeter042.alarmclock.feature.integrations.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Turns geofence transitions into rings: each triggering location alarm is checked with
 * [LocationAlarmRules.decide] (enabled, transition, active window, cooldown) and rung through
 * [AlarmEngine.triggerNow]; one-shot alarms are switched off afterwards (the engine does the same
 * when the ring starts, so either way it rings once).
 */
class LocationAlarmTrigger(
    private val repository: LocationAlarmRepository,
    private val engine: AlarmEngine,
    private val state: LocationAlarmState,
    private val clock: IntegrationClock = IntegrationClock.System,
) {
    private val log = IntegLog.location

    /** Returns how many alarms rang. */
    suspend fun onTransition(transition: GeofenceTrigger, requestIds: List<String>): Int {
        var rung = 0
        for (id in requestIds.mapNotNull(LocationAlarmRules::idOf).distinct()) {
            try {
                val now = clock.now()
                val alarm = repository.get(id)
                when (val decision = LocationAlarmRules.decide(alarm, transition, now, clock.zone(), state.lastRungAt(id))) {
                    is GeofenceDecision.Ignore -> log.i("Location alarm #$id not rung: ${decision.reason}")
                    is GeofenceDecision.Ring -> {
                        engine.triggerNow(RingKind.LOCATION, id, decision.alarm)
                        state.markRung(id, now)
                        rung++
                        log.i("Location alarm #$id rang ($transition)")
                        if (decision.disableAfter) {
                            repository.get(id)?.takeIf { it.enabled }?.let { repository.upsert(it.copy(enabled = false)) }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.e("Location alarm #$id could not ring", e)
            }
        }
        return rung
    }
}

/** Receives geofence transitions from Play services (explicit PendingIntent, not exported). */
class GeofenceBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TRANSITION) return
        val event = GeofencingEvent.fromIntent(intent) ?: return
        val graph = runCatching { context.appGraph() }.getOrNull() ?: return
        val app = context.applicationContext ?: context
        val pending = goAsync()
        graph.appScope.launch {
            try {
                withTimeoutOrNull(BUDGET_MILLIS) { handle(app, event, graph.locationAlarms, graph.engine) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                IntegLog.location.e("Geofence event failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, event: GeofencingEvent, repository: LocationAlarmRepository, engine: AlarmEngine) {
        val state = LocationAlarmState(context)
        if (event.hasError()) {
            IntegLog.location.w("Geofence error ${event.errorCode}")
            if (event.errorCode == GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE) {
                // Location was switched off: the system dropped every geofence.
                state.setRegisteredIds(emptySet())
                state.setStatus(state.status().copy(state = GeofenceState.LOCATION_OFF, registered = 0, updatedAt = System.currentTimeMillis()))
            }
            return
        }
        val transition = when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> GeofenceTrigger.ENTER
            Geofence.GEOFENCE_TRANSITION_EXIT -> GeofenceTrigger.EXIT
            else -> return
        }
        val ids = event.triggeringGeofences?.map { it.requestId }.orEmpty()
        if (ids.isEmpty()) return
        LocationAlarmTrigger(repository, engine, state).onTransition(transition, ids)
    }

    companion object {
        const val ACTION_TRANSITION = "io.github.tweeter042.alarmclock.integrations.GEOFENCE_TRANSITION"

        /** goAsync allows about 10 s. */
        private const val BUDGET_MILLIS = 9_000L
    }
}
