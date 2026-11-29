package io.github.tweeter042.alarmclock.feature.widgets.refresh

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.common.isUserUnlocked
import io.github.tweeter042.alarmclock.feature.widgets.glance.AlarmToggleWidget
import io.github.tweeter042.alarmclock.feature.widgets.glance.AlarmToggleWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.glance.ClockWidget
import io.github.tweeter042.alarmclock.feature.widgets.glance.ClockWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.glance.NapWidget
import io.github.tweeter042.alarmclock.feature.widgets.glance.NapWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.glance.NextAlarmWidget
import io.github.tweeter042.alarmclock.feature.widgets.glance.NextAlarmWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.glance.TimerPresetsWidget
import io.github.tweeter042.alarmclock.feature.widgets.glance.TimerPresetsWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.glance.WidgetClock
import io.github.tweeter042.alarmclock.feature.widgets.shortcut.AppShortcuts
import io.github.tweeter042.alarmclock.feature.widgets.tile.NapTileService
import io.github.tweeter042.alarmclock.feature.widgets.tile.NextAlarmTileService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.reflect.KClass

/** One kind of home-screen widget: its Glance widget and the receiver the launcher knows. */
internal enum class WidgetKind(val receiver: KClass<out GlanceAppWidgetReceiver>, val create: () -> GlanceAppWidget) {
    NEXT_ALARM(NextAlarmWidgetReceiver::class, ::NextAlarmWidget),
    CLOCK(ClockWidgetReceiver::class, ::ClockWidget),
    ALARM_TOGGLES(AlarmToggleWidgetReceiver::class, ::AlarmToggleWidget),
    NAP(NapWidgetReceiver::class, ::NapWidget),
    TIMER_PRESETS(TimerPresetsWidgetReceiver::class, ::TimerPresetsWidget),
    ;

    /** True if at least one widget of this kind is on a home screen. */
    fun isPlaced(context: Context): Boolean = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, receiver.java)).isNotEmpty()
    }.getOrDefault(false)
}

/**
 * Keeps everything outside the app in step with the alarms: home-screen widgets, Quick Settings
 * tiles, the alarm-group shortcuts, the redraw tick and the widget picker previews.
 *
 * Every part is bounded and fails on its own (a broken launcher never blocks the others or the
 * engine hook that calls this). Before the first unlock after a reboot nothing runs: launchers,
 * shortcuts and Glance's own storage are not available then, and the engine refreshes again
 * after unlock.
 */
internal object WidgetRefresher {
    private val mutex = Mutex()
    private const val STEP_TIMEOUT_MILLIS = 3_000L

    /** The whole refresh ends well within the engine's 10 s hook timeout. */
    private const val BUDGET_MILLIS = 8_000L

    suspend fun refreshAll(context: Context) {
        val app = context.applicationContext ?: context
        if (!app.isUserUnlocked()) {
            WidgetLog.i("Device locked: widgets refresh after unlock")
            return
        }
        bounded {
            mutex.withLock {
                step("widgets") { updateWidgets(app) }
                step("tiles") { requestTileUpdates(app) }
                step("shortcuts") { AppShortcuts.refresh(app, app.appGraph()) }
                step("ticker") { WidgetTicker.schedule(app, app.appGraph()) }
                step("previews") { WidgetPreviews.publishIfChanged(app, app.appGraph()) }
            }
        }
    }

    /** Widgets and the redraw tick only (widget buttons, ticks). */
    suspend fun refreshWidgets(context: Context) {
        val app = context.applicationContext ?: context
        if (!app.isUserUnlocked()) return
        bounded {
            mutex.withLock {
                step("widgets") { updateWidgets(app) }
                step("ticker") { WidgetTicker.schedule(app, app.appGraph()) }
            }
        }
    }

    private suspend fun bounded(block: suspend () -> Unit) {
        if (withTimeoutOrNull(BUDGET_MILLIS) { block() } == null) WidgetLog.w("Widget refresh took too long; the rest follows with the next one")
    }

    private suspend fun updateWidgets(context: Context) {
        // Compositions that are still running read the new time from the tick.
        WidgetClock.tick()
        for (kind in WidgetKind.entries) {
            if (kind.isPlaced(context)) kind.create().updateAll(context)
        }
    }

    private fun requestTileUpdates(context: Context) {
        for (service in listOf(NextAlarmTileService::class.java, NapTileService::class.java)) {
            try {
                TileService.requestListeningState(context, ComponentName(context, service))
            } catch (e: RuntimeException) {
                // Not the current user, or the tile is not added: nothing to update.
                WidgetLog.w("Tile ${service.simpleName} update not possible", e)
            }
        }
    }

    private suspend fun step(name: String, block: suspend () -> Unit) {
        try {
            if (withTimeoutOrNull(STEP_TIMEOUT_MILLIS) { block() } == null) WidgetLog.w("Refresh of $name timed out")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WidgetLog.e("Refresh of $name failed", e)
        }
    }
}
