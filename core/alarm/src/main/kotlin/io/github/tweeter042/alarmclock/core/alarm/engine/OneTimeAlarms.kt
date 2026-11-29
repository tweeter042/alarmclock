package io.github.tweeter042.alarmclock.core.alarm.engine

import io.github.tweeter042.alarmclock.core.alarm.EngineLog
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository

/**
 * What happens to a one-time alarm once its occurrence is over (dismissed — also on the watch or
 * in advance —, stopped automatically, or missed): it is switched off, and deleted if it deletes
 * itself after use (`Alarm.deleteAfterDismiss`, e.g. created by AlarmClock.ACTION_SET_ALARM with
 * EXTRA_SKIP_UI). Never called for a snooze. The STORED alarm decides, so an alarm that was made
 * repeating in the meantime is left alone. Deleting it changes the alarms, which reschedules.
 */
internal object OneTimeAlarms {

    /** Switches [alarmId] off unless it repeats, then deletes it if it deletes itself after use. */
    suspend fun finish(alarms: AlarmRepository, alarmId: Long): Boolean {
        alarms.update(alarmId) { if (it.repeat.isRepeating) it else it.copy(enabled = false, skippedOccurrenceAt = null) }
        return deleteIfUsedUp(alarms, alarmId)
    }

    /**
     * Deletes [alarmId] if it is a switched-off one-time alarm that deletes itself after use.
     * Returns true if it was deleted.
     */
    suspend fun deleteIfUsedUp(alarms: AlarmRepository, alarmId: Long): Boolean {
        val stored = alarms.getAlarm(alarmId) ?: return false
        // Switched on again in the meantime (or repeating): the user wants to keep it.
        if (!stored.deleteAfterDismiss || stored.repeat.isRepeating || stored.enabled) return false
        alarms.delete(alarmId)
        EngineLog.engine.i("One-time alarm #$alarmId deleted after use")
        return true
    }
}
