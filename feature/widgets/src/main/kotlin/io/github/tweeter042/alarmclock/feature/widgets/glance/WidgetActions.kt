package io.github.tweeter042.alarmclock.feature.widgets.glance

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.ToggleableStateKey
import io.github.tweeter042.alarmclock.core.model.alarm.isRepeating
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.widgets.common.TimerStarter
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.refresh.WidgetRefresher
import kotlinx.coroutines.CancellationException

/**
 * What the widget buttons do (plain class, unit tested with fakes). The engine reschedules by
 * itself after every repository change; the callbacks redraw the widgets right away as well.
 */
class WidgetActions(
    private val alarms: AlarmRepository,
    private val timers: TimerRepository,
    private val engine: AlarmEngine,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Skips the next ring of a repeating alarm, or switches a one-time alarm off. False if the alarm is gone or off. */
    suspend fun skipNext(alarmId: Long): Boolean = skipNextRing(alarms, engine, alarmId)

    suspend fun undoSkip(alarmId: Long) {
        if (alarms.getAlarm(alarmId) != null) engine.clearSkip(alarmId)
    }

    suspend fun setEnabled(alarmId: Long, enabled: Boolean) {
        if (alarms.getAlarm(alarmId) != null) alarms.setEnabled(alarmId, enabled)
    }

    suspend fun startNap(minutes: Int): Long = engine.startNap(minutes.coerceIn(1, 12 * 60))

    suspend fun startTimer(durationMs: Long, label: String): Long =
        TimerStarter(timers, engine, now).startIdenticalOrNew(durationMs, label)

    companion object {
        fun from(context: Context): WidgetActions {
            val graph = context.appGraph()
            return WidgetActions(graph.alarms, graph.timers, graph.engine)
        }
    }
}

/**
 * "Skip" on a widget or the tile: a repeating alarm skips its next ring, a one-time alarm is
 * dismissed in advance (switched off), like "Dismiss now" on the upcoming-alarm notification.
 * False if the alarm is gone or off.
 */
suspend fun skipNextRing(alarms: AlarmRepository, engine: AlarmEngine, alarmId: Long): Boolean {
    val alarm = alarms.getAlarm(alarmId)?.takeIf { it.enabled } ?: return false
    if (alarm.repeat.isRepeating) engine.skipNext(alarmId) else engine.dismissUpcoming(alarmId)
    return true
}

/** Parameter keys of the widget actions. */
internal object WidgetActionKeys {
    val AlarmId = ActionParameters.Key<Long>("alarm_id")
    val Minutes = ActionParameters.Key<Int>("minutes")
    val DurationMs = ActionParameters.Key<Long>("duration_ms")
    val Label = ActionParameters.Key<String>("label")
}

/** Base of the widget callbacks: runs the action, logs failures, then redraws every widget. */
abstract class WidgetCallback : ActionCallback {
    final override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        try {
            run(WidgetActions.from(context), parameters)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WidgetLog.e("Widget action ${javaClass.simpleName} failed", e)
        }
        WidgetRefresher.refreshWidgets(context.applicationContext)
    }

    protected abstract suspend fun run(actions: WidgetActions, parameters: ActionParameters)
}

class SkipNextCallback : WidgetCallback() {
    override suspend fun run(actions: WidgetActions, parameters: ActionParameters) {
        parameters[WidgetActionKeys.AlarmId]?.let { actions.skipNext(it) }
    }
}

class UndoSkipCallback : WidgetCallback() {
    override suspend fun run(actions: WidgetActions, parameters: ActionParameters) {
        parameters[WidgetActionKeys.AlarmId]?.let { actions.undoSkip(it) }
    }
}

/** The switch of the alarm switches widget; the new state arrives in [ToggleableStateKey]. */
class ToggleAlarmCallback : WidgetCallback() {
    override suspend fun run(actions: WidgetActions, parameters: ActionParameters) {
        val id = parameters[WidgetActionKeys.AlarmId] ?: return
        val checked = parameters[ToggleableStateKey] ?: return
        actions.setEnabled(id, checked)
    }
}

class StartNapCallback : WidgetCallback() {
    override suspend fun run(actions: WidgetActions, parameters: ActionParameters) {
        parameters[WidgetActionKeys.Minutes]?.let { actions.startNap(it) }
    }
}

class StartTimerCallback : WidgetCallback() {
    override suspend fun run(actions: WidgetActions, parameters: ActionParameters) {
        val duration = parameters[WidgetActionKeys.DurationMs] ?: return
        actions.startTimer(duration, parameters[WidgetActionKeys.Label].orEmpty())
    }
}
