package io.github.tweeter042.alarmclock.feature.widgets.refresh

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.common.runAsync
import io.github.tweeter042.alarmclock.feature.widgets.glance.firstOr
import io.github.tweeter042.alarmclock.feature.widgets.glance.usesLiveClock
import io.github.tweeter042.alarmclock.feature.widgets.model.TimerWidgetMapper
import io.github.tweeter042.alarmclock.feature.widgets.model.WidgetTicks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Redraws widgets when their text changes with time alone (see [WidgetTicks]). Uses one
 * non-waking alarm (RTC): it never wakes a sleeping phone, and a tick that came due while the
 * screen was off fires as soon as the phone wakes, so the widgets are current when they are seen.
 */
internal object WidgetTicker {
    const val ACTION_TICK = "io.github.tweeter042.alarmclock.widgets.action.TICK"
    private const val REQUEST_CODE = 0x57_49_44 // "WID"

    suspend fun schedule(context: Context, graph: AppGraph) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val placed = WidgetKind.entries.filter { it.isPlaced(context) }.toSet()
        val at = if (placed.isEmpty()) {
            null
        } else {
            val settings = firstOr(graph.settings.settings, AppSettings(), timeoutMillis = 1_500L)
            val timers = if (WidgetKind.TIMER_PRESETS in placed) firstOr(graph.timers.observeTimers(), emptyList<TimerModel>(), 1_500L) else emptyList()
            WidgetTicks.nextTick(
                now = now,
                zone = zone,
                countdownTo = graph.engine.nextAlarm.value?.triggerAt?.takeIf { WidgetKind.NEXT_ALARM in placed },
                dates = true,
                timerEnd = TimerWidgetMapper.nextEnd(timers, now),
                everyMinute = WidgetKind.CLOCK in placed && !usesLiveClock(settings),
            )
        }
        set(context, at)
    }

    // Exact only when canScheduleExactAlarms() allows it (the app holds USE_EXACT_ALARM, from core:alarm).
    @SuppressLint("MissingPermission")
    private fun set(context: Context, at: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(ACTION_TICK).setClass(context, WidgetUpdateReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (at == null) {
            alarms.cancel(intent)
            return
        }
        try {
            if (alarms.canScheduleExactAlarms()) {
                alarms.setExact(AlarmManager.RTC, at, intent)
            } else {
                alarms.setWindow(AlarmManager.RTC, at, WINDOW_MILLIS, intent)
            }
        } catch (e: SecurityException) {
            WidgetLog.w("Exact widget tick not allowed; using a window", e)
            alarms.setWindow(AlarmManager.RTC, at, WINDOW_MILLIS, intent)
        }
    }

    /** Re-arms the tick in the background (a widget was placed, updated by the launcher or removed). */
    fun scheduleSoon(context: Context) {
        val app = context.applicationContext ?: context
        try {
            val graph = app.appGraph()
            graph.appScope.launch {
                try {
                    schedule(app, graph)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    WidgetLog.w("Widget tick not scheduled", e)
                }
            }
        } catch (e: RuntimeException) {
            WidgetLog.w("Widget tick not scheduled", e)
        }
    }

    private const val WINDOW_MILLIS = 60_000L
}

/**
 * Receiver of every widget kind: Glance's receiver, plus re-arming the redraw tick when widgets
 * are placed (the launcher asks for a first update), updated or removed.
 */
abstract class TickingWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetTicker.scheduleSoon(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetTicker.scheduleSoon(context)
    }
}

/**
 * Redraw ticks of [WidgetTicker] and the system's time, time-zone and language changes (dates,
 * "Tomorrow", 12/24-hour texts and shortcut labels change with them).
 */
class WidgetUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = context.appGraph()
        when (intent.action) {
            WidgetTicker.ACTION_TICK -> runAsync(graph) { WidgetRefresher.refreshWidgets(context) }
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED ->
                runAsync(graph) { WidgetRefresher.refreshAll(context) }
        }
    }
}
