package io.github.tweeter042.alarmclock.feature.widgets.automation

import android.content.Context
import androidx.core.content.edit
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The result of an automation action, shown as a toast by [AutomationActivity]. */
sealed interface AutomationResult {
    /** [count] groups had that name (usually 1); [changed] = at least one was switched. */
    data class GroupChanged(val name: String, val enabled: Boolean, val count: Int, val changed: Boolean) : AutomationResult
    data class AllAlarmsChanged(val enabled: Boolean, val count: Int) : AutomationResult
    data class NapStarted(val minutes: Int, val ringsAt: Long) : AutomationResult

    /** [turnedOff] = a one-time alarm, which skipping switches off. */
    data class Skipped(val alarmId: Long, val time: AlarmTime, val occurrenceAt: Long?, val turnedOff: Boolean) : AutomationResult
    data class Failed(val error: AutomationError) : AutomationResult
}

enum class AutomationError {
    GROUP_NOT_FOUND,
    ALARM_NOT_FOUND,
    ALARM_OFF,
    NOTHING_TO_SKIP,
    INVALID_REQUEST,
    FAILED,
}

/**
 * Remembers which alarms "turn off all alarms" switched off, so "turn on all alarms" brings back
 * exactly those (and not, say, an old one-time alarm that would then ring at a random moment).
 */
interface AutomationMemory {
    suspend fun disabledByAutomation(): Set<Long>?
    suspend fun setDisabledByAutomation(ids: Set<Long>?)
}

/** [AutomationMemory] in the app's preferences. */
class PreferencesAutomationMemory(context: Context) : AutomationMemory {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override suspend fun disabledByAutomation(): Set<Long>? = withContext(Dispatchers.IO) {
        prefs.getStringSet(KEY_DISABLED, null)?.mapNotNull { it.toLongOrNull() }?.toSet()
    }

    override suspend fun setDisabledByAutomation(ids: Set<Long>?) {
        withContext(Dispatchers.IO) {
            prefs.edit(commit = true) {
                if (ids == null) remove(KEY_DISABLED) else putStringSet(KEY_DISABLED, ids.map { it.toString() }.toSet())
            }
        }
    }

    private companion object {
        const val FILE = "widget_automation"
        const val KEY_DISABLED = "disabled_by_all_off"
    }
}

/**
 * Carries out [AutomationAction]s with the repositories and the engine (which reschedules by
 * itself after every repository change).
 *
 * - Groups are found by id, or by name ignoring case; every group with that name is switched.
 * - "All alarms off" switches off every alarm that is on and remembers them; "all alarms on"
 *   switches those back on. Without such a record it switches on the repeating alarms only.
 * - "Skip next" skips the next ring of a repeating alarm; a one-time alarm is dismissed in advance
 *   (switched off), the same as "Dismiss now" on the upcoming-alarm notification. Without an id it
 *   picks the alarm (not a nap or calendar alarm) that rings next.
 */
class AutomationExecutor(
    private val alarms: AlarmRepository,
    private val engine: AlarmEngine,
    private val memory: AutomationMemory,
) {
    suspend fun execute(action: AutomationAction): AutomationResult = try {
        when (action) {
            is AutomationAction.SetGroupEnabled -> setGroup(action.group, action.enabled)
            is AutomationAction.SetAllAlarmsEnabled -> setAll(action.enabled)
            is AutomationAction.StartNap -> AutomationResult.NapStarted(action.minutes, engine.startNap(action.minutes))
            is AutomationAction.SkipNext -> skip(action.alarmId)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        WidgetLog.e("Automation ${action.javaClass.simpleName} failed", e)
        AutomationResult.Failed(AutomationError.FAILED)
    }

    private suspend fun setGroup(ref: GroupRef, enabled: Boolean): AutomationResult {
        val groups = alarms.getGroups()
        val matching = when (ref) {
            is GroupRef.ById -> groups.filter { it.id == ref.id }
            is GroupRef.ByName -> groups.filter { it.name.trim().equals(ref.name.trim(), ignoreCase = true) }
        }
        if (matching.isEmpty()) return AutomationResult.Failed(AutomationError.GROUP_NOT_FOUND)
        var changed = false
        for (group in matching) {
            if (group.enabled != enabled) {
                alarms.setGroupEnabled(group.id, enabled)
                changed = true
            }
        }
        return AutomationResult.GroupChanged(matching.first().name, enabled, matching.size, changed)
    }

    private suspend fun setAll(enabled: Boolean): AutomationResult {
        val all = alarms.getAlarms()
        return if (!enabled) {
            val on = all.filter { it.enabled }
            on.forEach { alarms.setEnabled(it.id, false) }
            // Several "off" requests in a row keep the first record (the later ones find nothing on).
            val remembered = memory.disabledByAutomation().orEmpty()
            memory.setDisabledByAutomation(remembered + on.map { it.id })
            AutomationResult.AllAlarmsChanged(enabled = false, count = on.size)
        } else {
            val remembered = memory.disabledByAutomation()
            val toEnable = if (remembered != null) {
                all.filter { !it.enabled && it.id in remembered }
            } else {
                all.filter { !it.enabled && it.repeat.isRepeating }
            }
            toEnable.forEach { alarms.setEnabled(it.id, true) }
            memory.setDisabledByAutomation(null)
            AutomationResult.AllAlarmsChanged(enabled = true, count = toEnable.size)
        }
    }

    private suspend fun skip(alarmId: Long?): AutomationResult {
        val alarm: Alarm = if (alarmId != null) {
            val found = alarms.getAlarm(alarmId) ?: return AutomationResult.Failed(AutomationError.ALARM_NOT_FOUND)
            if (!found.enabled) return AutomationResult.Failed(AutomationError.ALARM_OFF)
            found
        } else {
            nextRinging() ?: return AutomationResult.Failed(AutomationError.NOTHING_TO_SKIP)
        }
        val occurrence = engine.nextOccurrenceOf(alarm.id) ?: return AutomationResult.Failed(AutomationError.NOTHING_TO_SKIP)
        return if (alarm.repeat.isRepeating) {
            engine.skipNext(alarm.id)
            val skipped = alarms.getAlarm(alarm.id)?.skippedOccurrenceAt ?: occurrence
            AutomationResult.Skipped(alarm.id, alarm.time, skipped, turnedOff = false)
        } else {
            engine.dismissUpcoming(alarm.id)
            AutomationResult.Skipped(alarm.id, alarm.time, occurrence, turnedOff = true)
        }
    }

    /** The enabled alarm with the earliest next ring (naps and calendar alarms are not alarms here). */
    private suspend fun nextRinging(): Alarm? {
        val next = engine.nextAlarm.value
        if (next != null && next.kind == RingKind.ALARM) {
            alarms.getAlarm(next.sourceId)?.takeIf { it.enabled }?.let { return it }
        }
        return alarms.getAlarms()
            .filter { it.enabled }
            .mapNotNull { alarm -> engine.nextOccurrenceOf(alarm.id)?.let { alarm to it } }
            .minByOrNull { it.second }
            ?.first
    }
}
