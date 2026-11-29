package io.github.tweeter042.alarmclock.feature.widgets.tile

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.common.WidgetLog
import io.github.tweeter042.alarmclock.feature.widgets.common.alarmListIntent
import io.github.tweeter042.alarmclock.feature.widgets.glance.kindTitle
import io.github.tweeter042.alarmclock.feature.widgets.glance.orDefault
import io.github.tweeter042.alarmclock.feature.widgets.model.NapOptions
import io.github.tweeter042.alarmclock.feature.widgets.model.NextAlarmDisplay
import io.github.tweeter042.alarmclock.feature.widgets.model.NextAlarmMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.ui.R as UiR

/** What a tile shows. */
data class TileContent(
    val active: Boolean,
    val label: String,
    val subtitle: String,
    val description: String,
)

/** Tile texts (unit tested through Robolectric with the real EN/TH strings). */
internal object TileTexts {

    fun nextAlarm(context: Context, f: UiFormatters, display: NextAlarmDisplay, now: Long, zone: ZoneId): TileContent {
        val label = context.getString(R.string.widget_tile_next_label)
        if (display !is NextAlarmDisplay.Upcoming) {
            val none = context.getString(UiR.string.ui_no_alarms_title)
            return TileContent(active = false, label = label, subtitle = none, description = "$label, $none")
        }
        val day = f.time.relativeDay(Instant.ofEpochMilli(display.triggerAt).atZone(zone).toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
        val subtitle = context.getString(R.string.widget_tile_day_time, day, f.time.time(display.time))
        val title = context.getString(if (display.snoozed) R.string.widget_snoozed else kindTitle(display.kind))
        val spoken = listOf(title, f.time.dayAndTime(display.triggerAt, zone, now), display.label).filter { it.isNotBlank() }.joinToString(", ")
        return TileContent(active = true, label = if (display.snoozed) title else label, subtitle = subtitle, description = spoken)
    }

    fun nap(context: Context, f: UiFormatters, pendingAt: Long?, zone: ZoneId): TileContent {
        val label = context.getString(R.string.widget_tile_nap_label, f.time.number(NapOptions.QUICK_MINUTES))
        return if (pendingAt == null) {
            val subtitle = context.getString(R.string.widget_tile_nap_idle)
            TileContent(active = false, label = label, subtitle = subtitle, description = "$label, $subtitle")
        } else {
            val subtitle = context.getString(R.string.widget_nap_rings_at, f.time.time(pendingAt, zone))
            TileContent(active = true, label = label, subtitle = subtitle, description = "$label, $subtitle")
        }
    }
}

/**
 * Base of the tiles: observes the app's data while the tile is listening (the Quick Settings panel
 * is open, or the app asked through `requestListeningState`) and shows it.
 */
abstract class AppTileService : TileService() {
    private var scope: CoroutineScope? = null

    protected val graph: AppGraph get() = applicationContext.appGraph()

    override fun onStartListening() {
        super.onStartListening()
        scope?.cancel()
        val listening = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = listening
        listening.launch {
            try {
                observe { content -> show(content) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                WidgetLog.e("${javaClass.simpleName} could not read its data", e)
            }
        }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onDestroy() {
        scope?.cancel()
        scope = null
        super.onDestroy()
    }

    /** Collects the data and calls [show] with each new [TileContent]. */
    protected abstract suspend fun observe(show: (TileContent) -> Unit)

    protected abstract val iconRes: Int

    private fun show(content: TileContent) {
        val tile = qsTile ?: return
        tile.state = if (content.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = content.label
        tile.subtitle = content.subtitle
        tile.contentDescription = content.description
        tile.stateDescription = content.subtitle
        tile.icon = Icon.createWithResource(this, iconRes)
        tile.updateTile()
    }

    protected fun formatters(settings: AppSettings): UiFormatters = UiFormatters.from(this, settings.region)

    /** Opens [intent] and closes the panel (after unlocking, if the device is locked). */
    protected fun openAndCollapse(intent: Intent) {
        val pending = PendingIntent.getActivity(this, intent.component?.className.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val open = Runnable {
            try {
                startActivityAndCollapse(pending)
            } catch (e: RuntimeException) {
                WidgetLog.e("${javaClass.simpleName}: could not open ${intent.component?.className}", e)
            }
        }
        if (isLocked) unlockAndRun(open) else open.run()
    }
}

/**
 * "Next alarm" tile: shows when the next alarm rings. Tapping it asks whether to skip that ring
 * (repeating alarms) or switch it off (one-time alarms) in [SkipNextConfirmActivity]; for naps,
 * calendar alarms and snoozes it opens the app. Long-press opens the app ([TilePreferencesActivity]).
 */
class NextAlarmTileService : AppTileService() {
    override val iconRes: Int = R.drawable.widget_ic_alarm

    override suspend fun observe(show: (TileContent) -> Unit) {
        val graph = graph
        combine(
            graph.settings.settings.orDefault(AppSettings(), "Settings"),
            graph.engine.nextAlarm,
            graph.alarms.observeAlarms().orDefault(emptyList(), "Alarms"),
            graph.engine.activeRing,
        ) { settings, next, alarms, ring -> content(settings, next, alarms, ring) }
            .collect(show)
    }

    private fun content(settings: AppSettings, next: NextAlarm?, alarms: List<Alarm>, ring: ActiveRing?): TileContent {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        return TileTexts.nextAlarm(this, formatters(settings), NextAlarmMapper.map(next, alarms, ring, now, zone), now, zone)
    }

    override fun onClick() {
        super.onClick()
        val graph = graph
        val next = graph.engine.nextAlarm.value
        val ring = graph.engine.activeRing.value
        val snoozeEnd = next != null && ring != null && ring.state == RingState.SNOOZED &&
            ring.sourceId == next.sourceId && ring.snoozedUntil == next.triggerAt
        // The sheet itself checks the alarm again (and closes if there is nothing to skip).
        val skippable = next != null && next.kind == RingKind.ALARM && !snoozeEnd
        openAndCollapse(if (skippable) SkipNextConfirmActivity.intent(this) else alarmListIntent(this))
    }
}

/**
 * "Nap 20 min" tile: starts a 20-minute nap; while a nap is set it is on and shows when it rings
 * (tapping it then opens the app). Long-press opens the app ([TilePreferencesActivity]).
 */
class NapTileService : AppTileService() {
    override val iconRes: Int = R.drawable.widget_ic_nap

    override suspend fun observe(show: (TileContent) -> Unit) {
        val graph = graph
        combine(graph.settings.settings.orDefault(AppSettings(), "Settings"), graph.engine.nextAlarm) { settings, next ->
            TileTexts.nap(this, formatters(settings), NapOptions.pendingNapAt(next, System.currentTimeMillis()), ZoneId.systemDefault())
        }.collect(show)
    }

    override fun onClick() {
        super.onClick()
        val graph = graph
        if (NapOptions.pendingNapAt(graph.engine.nextAlarm.value, System.currentTimeMillis()) != null) {
            openAndCollapse(alarmListIntent(this))
            return
        }
        // Application scope: the nap is set even if the panel closes and the tile unbinds meanwhile.
        graph.appScope.launch {
            try {
                graph.engine.startNap(NapOptions.QUICK_MINUTES)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                WidgetLog.e("Nap tile: nap not started", e)
            }
        }
    }
}

/**
 * Long-press on one of the tiles (ACTION_QS_TILE_PREFERENCES): opens the app's alarm list.
 */
class TilePreferencesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { startActivity(alarmListIntent(this)) }.onFailure { WidgetLog.e("Could not open the app from a tile", it) }
        finish()
    }
}
