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
    val style = widgetStyle
    val f = rememberWidgetFormatters(settings)
    val m = WidgetMeasure(context, style)
    val openTimers = openIntentAction(MainIntents.openRoute(context, MainIntents.ROUTE_TIMER))
    val title = context.getString(R.string.widget_timers_title)
    val padding = 12f
    val innerWidth = size.width.value - padding * 2 - style.shadowX - style.borderWidth * 2
    val innerHeight = size.height.value - padding * 2 - style.shadowY - style.borderWidth * 2
    // Three columns of presets (two below 240 dp) with play icons; with large text the icons go
    // first, then columns, until every label fits.
    val labels = state.presets.map { presetLabel(it, f) }
    val widest = if (size.width >= 240.dp) 3 else 2
    val choices = (widest downTo 1).flatMap { listOf(it to true, it to false) }
    val (columns, icons) = choices.firstOrNull { (columns, icons) ->
        val each = (innerWidth - GAP_DP * (columns - 1)) / columns
        labels.all { m.buttonWidth(it, hasIcon = icons, fillWidth = true) <= each }
    } ?: (1 to false)
    // Header, then one line per running timer, then as many rows of presets as fit.
    val headerHeight = maxOf(18f, m.textHeight(WidgetText.Title, title)) + 8f
    val activeHeight = state.active.size * (16f + maxOf(16f, m.textHeight(WidgetText.Body), m.textHeight(WidgetText.Body, sizeDp = 16f * m.fontScale)) + GAP_DP)
    val buttonHeight = m.buttonHeight()
    val available = innerHeight - headerHeight - activeHeight
    val fullRows = ((available + GAP_DP) / (buttonHeight + GAP_DP)).toInt().coerceAtMost(3)
    // No full row left: one squeezed row (less padding, then smaller text) while it can still be read.
    val squeezed = fullRows == 0 && (state.active.isEmpty() || available >= m.buttonHeight(compact = true) - 12f)
    val rows = if (squeezed) 1 else fullRows
    val presets = state.presets.take(rows * columns)
    val each = (innerWidth - GAP_DP * (columns - 1)) / columns
    val fit = m.buttonFit(presets.map { presetLabel(it, f) }, each, if (squeezed) available else buttonHeight, hasIcon = icons)

    WidgetFrame(onClick = null, description = null, padding = padding.dp) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(
                GlanceModifier.fillMaxWidth().padding(bottom = 8.dp).clickable(openTimers)
                    .semantics { contentDescription = context.getString(R.string.widget_open_timers_cd) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WidgetIcon(R.drawable.widget_ic_timer, colors.readableAccent, size = 18.dp)
                Spacer(GlanceModifier.width(6.dp))
                WidgetLabel(title, WidgetText.Title, colors.onBackground, modifier = GlanceModifier.defaultWeight())
                if (state.activeHidden > 0) {
                    val more = context.resources.getQuantityString(R.plurals.widget_timers_more, state.activeHidden, state.activeHidden)
                    WidgetLabel(f.time.localize(more), WidgetText.Caption, colors.muted)
                }
            }
            state.active.forEach { timer -> ActiveTimerRow(timer, f, now, elapsedRealtime) }
            if (state.presets.isEmpty()) {
                Column(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
                    WidgetLabel(context.getString(R.string.widget_timers_empty), WidgetText.Caption, colors.muted, maxLines = 3, align = TextAlign.Center)
                }
            } else {
                presets.chunked(columns).forEachIndexed { index, row ->
                    if (index > 0) Spacer(GlanceModifier.height(GAP_DP.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        row.forEachIndexed { i, preset ->
                            if (i > 0) Spacer(GlanceModifier.width(GAP_DP.dp))
                            PresetButton(preset, f, GlanceModifier.defaultWeight(), icon = icons, fit = fit)
                        }
                        // Keep the last row's buttons as wide as the others.
                        repeat(columns - row.size) {
                            Spacer(GlanceModifier.width(GAP_DP.dp))
                            Spacer(GlanceModifier.defaultWeight())
                        }
                    }
                }
            }
        }
    }
}

private const val GAP_DP = 6f

/** A preset's button text: its name, else its length. */
private fun presetLabel(preset: TimerPreset, f: UiFormatters): String =
    preset.label.trim().ifEmpty { f.duration.durationWithSeconds(preset.durationMs) }

@Composable
private fun PresetButton(preset: TimerPreset, f: UiFormatters, modifier: GlanceModifier, icon: Boolean, fit: ButtonFit) {
    val context = LocalContext.current
    val name = preset.label.trim()
    WidgetButton(
        text = presetLabel(preset, f),
        onClick = actionRunCallback<StartTimerCallback>(
            actionParametersOf(WidgetActionKeys.DurationMs to preset.durationMs, WidgetActionKeys.Label to name),
        ),
        modifier = modifier,
        icon = if (icon) R.drawable.widget_ic_play else null,
        kind = ButtonKind.Tonal,
        description = context.getString(
            R.string.widget_timer_start_cd,
            listOf(name, f.duration.durationWithSeconds(preset.durationMs, DurationStyle.LONG)).filter { it.isNotBlank() }.joinToString(", "),
        ),
        compact = true,
        fillWidth = true,
        fit = fit,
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
