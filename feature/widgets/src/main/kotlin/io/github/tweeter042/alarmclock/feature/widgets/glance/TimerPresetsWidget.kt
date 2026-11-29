package io.github.tweeter042.alarmclock.feature.widgets.glance

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.text.TextAlign
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerPreset
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.refresh.TickingWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.model.TimerWidgetMapper
import io.github.tweeter042.alarmclock.feature.widgets.model.TimerWidgetState
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetTheme

/**
 * Timer presets (2×2 up to 4×4): the saved presets as buttons that start a timer in one tap, with
 * running timers above them counting down live (Chronometer). Tapping the title or a running
 * timer opens the timer screen.
 */
class TimerPresetsWidget : GlanceAppWidget() {

    /** Exact sizes: as many preset rows as fit. */
    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode = SizeMode.Responsive(setOf(PREVIEW))

    override val stateDefinition: GlanceStateDefinition<*>? = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.appGraph()
        val settingsFlow = graph.settingsFlow()
        val timersFlow = graph.timers.observeTimers().orDefault(emptyList(), "Timers")
        val presetsFlow = graph.timers.observePresets().orDefault(emptyList(), "Timer presets")
        val initialSettings = firstOr(settingsFlow, AppSettings())
        val initialTimers = firstOr(timersFlow, emptyList<TimerModel>())
        val initialPresets = firstOr(presetsFlow, emptyList<TimerPreset>())
        provideContent {
            val settings by settingsFlow.collectAsState(initialSettings)
            val timers by timersFlow.collectAsState(initialTimers)
            val presets by presetsFlow.collectAsState(initialPresets)
            val now = rememberWidgetNow(timers)
            // The same moment on the clock Chronometers count with.
            val elapsed = remember(now) { SystemClock.elapsedRealtime() - (System.currentTimeMillis() - now) }
            val theme = remember(settings.appearance, settings.accessibility) { WidgetTheme.from(settings.appearance, settings.accessibility) }
            ProvideWidgetTheme(theme) {
                TimerPresetsContent(TimerWidgetMapper.map(timers, presets), settings, now, elapsed)
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val settings = WidgetSamples.settings(context)
        provideContent {
            ProvideWidgetTheme(WidgetTheme.from(settings.appearance, settings.accessibility)) {
                TimerPresetsContent(TimerWidgetMapper.map(emptyList(), WidgetSamples.presets(LocalContext.current)), settings, System.currentTimeMillis(), SystemClock.elapsedRealtime())
            }
        }
    }

    companion object {
        val PREVIEW = DpSize(250.dp, 180.dp)
    }
}

class TimerPresetsWidgetReceiver : TickingWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimerPresetsWidget()
}

/**
 * @param elapsedRealtime [SystemClock.elapsedRealtime] at [now]: Chronometers count from that clock.
 */
@Composable
internal fun TimerPresetsContent(state: TimerWidgetState, settings: AppSettings, now: Long, elapsedRealtime: Long) {
    val context = LocalContext.current
    val colors = widgetColors
    val size = LocalSize.current
    val f = rememberWidgetFormatters(settings)
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val columns = if (size.width >= 240.dp) 3 else 2
    val openTimers = openIntentAction(MainIntents.openRoute(context, MainIntents.ROUTE_TIMER))
    // Header, then one line per running timer, then as many rows of presets as fit.
    val headerDp = 30f * fontScale
    val activeDp = state.active.size * 44f * fontScale
    val rowDp = 40f * fontScale
    val padding = 12f
    val available = size.height.value - padding * 2 - headerDp - activeDp - widgetStyle.shadowY - widgetStyle.borderWidth * 2
    val rows = (available / rowDp).toInt().coerceIn(1, 3)
    val presets = state.presets.take(rows * columns)

    WidgetFrame(onClick = null, description = null, padding = padding.dp) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(
                GlanceModifier.fillMaxWidth().padding(bottom = 8.dp).clickable(openTimers)
                    .semantics { contentDescription = context.getString(R.string.widget_open_timers_cd) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WidgetIcon(R.drawable.widget_ic_timer, colors.accent, size = 18.dp)
                Spacer(GlanceModifier.width(6.dp))
                WidgetLabel(context.getString(R.string.widget_timers_title), WidgetText.Title, colors.onBackground, modifier = GlanceModifier.defaultWeight())
                if (state.activeHidden > 0) {
                    WidgetLabel(context.resources.getQuantityString(R.plurals.widget_timers_more, state.activeHidden, state.activeHidden), WidgetText.Caption, colors.muted)
                }
            }
            state.active.forEach { timer -> ActiveTimerRow(timer, f, now, elapsedRealtime) }
            if (presets.isEmpty()) {
                Column(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
                    WidgetLabel(context.getString(R.string.widget_timers_empty), WidgetText.Caption, colors.muted, maxLines = 3, align = TextAlign.Center)
                }
            } else {
                presets.chunked(columns).forEachIndexed { index, row ->
                    if (index > 0) Spacer(GlanceModifier.height(6.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        row.forEachIndexed { i, preset ->
                            if (i > 0) Spacer(GlanceModifier.width(6.dp))
                            PresetButton(preset, f, GlanceModifier.defaultWeight())
                        }
                        // Keep the last row's buttons as wide as the others.
                        repeat(columns - row.size) {
                            Spacer(GlanceModifier.width(6.dp))
                            Spacer(GlanceModifier.defaultWeight())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetButton(preset: TimerPreset, f: UiFormatters, modifier: GlanceModifier) {
    val context = LocalContext.current
    val length = f.duration.durationWithSeconds(preset.durationMs)
    val name = preset.label.trim()
    WidgetButton(
        text = if (name.isEmpty()) length else name,
        onClick = actionRunCallback<StartTimerCallback>(
            actionParametersOf(WidgetActionKeys.DurationMs to preset.durationMs, WidgetActionKeys.Label to name),
        ),
        modifier = modifier,
        icon = R.drawable.widget_ic_play,
        kind = ButtonKind.Tonal,
        description = context.getString(
            R.string.widget_timer_start_cd,
            listOf(name, f.duration.durationWithSeconds(preset.durationMs, DurationStyle.LONG)).filter { it.isNotBlank() }.joinToString(", "),
        ),
        compact = true,
        fillWidth = true,
    )
}

@Composable
private fun ActiveTimerRow(timer: TimerModel, f: UiFormatters, now: Long, elapsedRealtime: Long) {
    val context = LocalContext.current
    val colors = widgetColors
    val style = widgetStyle
    val name = timer.label.trim().ifEmpty { f.duration.durationWithSeconds(timer.durationMs) }
    val endAt = timer.endAt
    val ringing = timer.state == TimerState.RINGING || (timer.state == TimerState.RUNNING && endAt != null && endAt <= now)
    val left = when {
        ringing -> 0L
        timer.state == TimerState.RUNNING && endAt != null -> endAt - now
        else -> timer.remainingMs
    }.coerceAtLeast(0L)
    val status = when {
        ringing -> context.getString(R.string.widget_timer_ringing)
        timer.state == TimerState.PAUSED -> context.getString(R.string.widget_timer_paused)
        else -> null
    }
    val description = context.getString(R.string.widget_timer_running_cd, name, status ?: f.duration.durationWithSeconds(left, DurationStyle.LONG))
    Row(
        GlanceModifier.fillMaxWidth()
            .padding(bottom = 6.dp)
            .clickable(openIntentAction(MainIntents.openRoute(context, MainIntents.ROUTE_TIMER)))
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            GlanceModifier.fillMaxWidth().background((if (ringing) colors.accent else colors.surface).provider)
                .cornerRadius(minOf(style.cornerRadius, 16f).dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val textColor = if (ringing) colors.onAccent else colors.onSurface
            WidgetIcon(if (ringing) R.drawable.widget_ic_hourglass else R.drawable.widget_ic_timer, textColor, size = 16.dp)
            Spacer(GlanceModifier.width(8.dp))
            WidgetLabel(name, WidgetText.Body, textColor, modifier = GlanceModifier.defaultWeight())
            when {
                status != null && ringing -> WidgetLabel(status, WidgetText.Body, textColor, bold = true)
                timer.state == TimerState.RUNNING -> CountdownChronometer(elapsedRealtime + left, running = true, color = colors.onSurface, sizeSp = 16f)
                else -> {
                    WidgetLabel(f.duration.countdown(left), WidgetText.Body, colors.muted)
                    if (status != null) {
                        Spacer(GlanceModifier.width(6.dp))
                        WidgetLabel(status, WidgetText.Caption, colors.muted)
                    }
                }
            }
        }
    }
}
