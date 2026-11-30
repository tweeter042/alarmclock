package io.github.tweeter042.alarmclock.feature.widgets.glance

import android.content.Context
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
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.text.TextAlign
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.refresh.TickingWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.model.NextAlarmDisplay
import io.github.tweeter042.alarmclock.feature.widgets.model.NextAlarmMapper
import io.github.tweeter042.alarmclock.feature.widgets.model.SkipAction
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.ui.R as UiR

/**
 * Next alarm (2×1 up to 4×2): the time in the theme's clock font, day and label, "in 7 h 23 min"
 * and a Skip button (Turn off for one-time alarms). A skip set on an earlier alarm shows with an
 * Undo. Tapping the widget opens the app.
 */
class NextAlarmWidget : GlanceAppWidget() {

    /** Exact sizes: the time is measured to fill the widget (portrait and landscape sizes). */
    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode = SizeMode.Responsive(setOf(WIDE, LARGE))

    override val stateDefinition: GlanceStateDefinition<*>? = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.appGraph()
        val settingsFlow = graph.settingsFlow()
        val alarmsFlow = graph.alarmsFlow()
        val initialSettings = firstOr(settingsFlow, AppSettings())
        val initialAlarms = firstOr(alarmsFlow, emptyList())
        // Right after the process starts the engine may still be computing the next alarm.
        if (graph.engine.nextAlarm.value == null && initialAlarms.any { it.enabled }) {
            withTimeoutOrNull(ENGINE_WAIT_MILLIS) { graph.engine.nextAlarm.first { it != null } }
        }
        provideContent {
            val settings by settingsFlow.collectAsState(initialSettings)
            val alarms by alarmsFlow.collectAsState(initialAlarms)
            val next by graph.engine.nextAlarm.collectAsState()
            val ring by graph.engine.activeRing.collectAsState()
            val now = rememberWidgetNow(next, alarms, ring)
            val zone = ZoneId.systemDefault()
            val theme = remember(settings.appearance, settings.accessibility) { WidgetTheme.from(settings.appearance, settings.accessibility) }
            ProvideWidgetTheme(theme) {
                NextAlarmContent(NextAlarmMapper.map(next, alarms, ring, now, zone), settings, now, zone)
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val settings = WidgetSamples.settings(context)
        provideContent {
            val now = System.currentTimeMillis()
            ProvideWidgetTheme(WidgetTheme.from(settings.appearance, settings.accessibility)) {
                NextAlarmContent(WidgetSamples.nextAlarm(LocalContext.current, now), settings, now)
            }
        }
    }

    companion object {
        val COMPACT = DpSize(110.dp, 48.dp)
        val WIDE = DpSize(200.dp, 48.dp)
        val TALL = DpSize(110.dp, 110.dp)
        val LARGE = DpSize(200.dp, 110.dp)
        private const val ENGINE_WAIT_MILLIS = 2_000L
    }
}

class NextAlarmWidgetReceiver : TickingWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextAlarmWidget()
}

@Composable
internal fun NextAlarmContent(display: NextAlarmDisplay, settings: AppSettings, now: Long, zone: ZoneId = ZoneId.systemDefault()) {
    val context = LocalContext.current
    val colors = widgetColors
    val size = LocalSize.current
    val tall = size.height >= 100.dp
    val wide = size.width >= 190.dp
    val open = openAppAction(context)

    if (display !is NextAlarmDisplay.Upcoming) {
        val title = context.getString(UiR.string.ui_no_alarms_title)
        val hint = context.getString(R.string.widget_no_alarms_hint)
        WidgetFrame(onClick = open, description = "$title. $hint") {
            Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WidgetIcon(R.drawable.widget_ic_alarm_off, colors.muted, size = 20.dp)
                    Spacer(GlanceModifier.width(8.dp))
                    WidgetLabel(title, WidgetText.Title, colors.onBackground)
                }
                if (tall || wide) WidgetLabel(hint, WidgetText.Caption, colors.muted, maxLines = 2)
            }
        }
        return
    }

    val f = rememberWidgetFormatters(settings)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val day = f.time.relativeDay(Instant.ofEpochMilli(display.triggerAt).atZone(zone).toLocalDate(), today)
    val parts = f.time.parts(display.time.hour, display.time.minute)
    val countdown = f.duration.until(display.remainingMillis)
    val title = context.getString(if (display.snoozed) R.string.widget_snoozed else kindTitle(display.kind))
    val spoken = listOf(
        title,
        f.time.dayAndTime(display.triggerAt, zone, now),
        context.getString(UiR.string.ui_rings_in, f.duration.until(display.remainingMillis, DurationStyle.LONG)),
        display.label,
    ).filter { it.isNotBlank() }.joinToString(", ")
    val padding = if (tall) 14.dp else 10.dp
    val style = widgetStyle
    val m = WidgetMeasure(context, style)
    val innerWidth = (size.width - padding * 2 - style.shadowX.dp - style.borderWidth.dp * 2).value
    val innerHeight = (size.height - padding * 2 - style.shadowY.dp - style.borderWidth.dp * 2).value
    val clockFont = widgetTheme.spec.clockFont
    val minTime = m.minTime()
    val skipLabel = context.getString(if (display.skip == SkipAction.TURN_OFF) R.string.widget_turn_off else R.string.widget_skip)
    val hasSkip = display.skip != SkipAction.NONE
    fun fitTime(width: Float, height: Float, maxDp: Float) = m.fitTime(clockFont, parts.digits, parts.amPm, width, height, maxDp)

    // Each layout drops what fits least (with large text) until the time is big enough to read;
    // TalkBack still reads everything from the description.
    WidgetFrame(onClick = open, description = spoken, padding = padding) {
        when {
            // 2×1: the time, and how long until it rings when there is room.
            !tall && !wide -> {
                val withCountdown = fitTime(innerWidth, innerHeight - m.textHeight(WidgetText.Caption, countdown), maxDp = 44f)
                val showCountdown = withCountdown.time.sizeDp >= minTime
                Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    TimeRow(parts.digits, parts.amPm, if (showCountdown) withCountdown else fitTime(innerWidth, innerHeight, maxDp = 44f))
                    if (showCountdown) WidgetLabel(countdown, WidgetText.Caption, colors.muted)
                }
            }
            // 3×1 and 4×1: time, countdown and label, Skip.
            !tall -> {
                // The countdown first: it is what a glance is for, and it says the day as well.
                val line = listOf(countdown, display.label).filter { it.isNotBlank() }.joinToString(" · ")
                val lineHeight = m.textHeight(WidgetText.Caption, line)
                val textButtonFits = size.width >= 250.dp && m.buttonHeight() <= innerHeight
                val choices = listOf(true to textButtonFits, true to false, false to textButtonFits, false to false).distinct()
                val (showLine, textButton, fit) = choices.map { (showLine, textButton) ->
                    val button = when {
                        !hasSkip -> 0f
                        textButton -> m.buttonWidth(skipLabel, hasIcon = true) + 8f
                        else -> m.buttonWidth(null, hasIcon = true) + 8f
                    }
                    Triple(showLine, textButton, fitTime(innerWidth - button, innerHeight - if (showLine) lineHeight else 0f, maxDp = 44f))
                }.let { fits -> fits.firstOrNull { it.third.time.sizeDp >= minTime } ?: fits.last() }
                Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                        TimeRow(parts.digits, parts.amPm, fit)
                        if (showLine) WidgetLabel(line, WidgetText.Caption, colors.muted)
                    }
                    if (hasSkip) Spacer(GlanceModifier.width(8.dp))
                    SkipButton(display, iconOnly = !textButton)
                }
            }
            // 2×2 up to 4×2.
            else -> {
                val skipped = display.skippedEarlier?.takeIf { wide }
                val skippedText = skipped?.let { context.getString(R.string.widget_skipped, f.time.time(it.time)) }
                val hasButtons = hasSkip || skipped != null
                val details = (if (wide) listOf(display.label, countdown) else listOf(day, display.label, countdown))
                    .filter { it.isNotBlank() }.joinToString(" · ")
                val detailLines = when {
                    wide || m.textWidth(details, WidgetText.Caption) <= innerWidth -> 1
                    else -> 2
                }
                val headerHeight = maxOf(18f, m.textHeight(WidgetText.Title, title))
                val buttonRow = if (hasButtons) m.buttonHeight() + 8f else 0f
                // Header, then the details' second line, then the details go first.
                val choices = buildList {
                    add(true to detailLines)
                    add(false to detailLines)
                    if (detailLines > 1) add(false to 1)
                    add(false to 0)
                }
                val (showHeader, lines, fit) = choices.map { (showHeader, lines) ->
                    val reserved = (if (showHeader) headerHeight else 0f) + m.textHeight(WidgetText.Caption, details, lines) + buttonRow + SLACK_DP
                    Triple(showHeader, lines, fitTime(innerWidth, innerHeight - reserved, maxDp = 96f))
                }.let { fits -> fits.firstOrNull { it.third.time.sizeDp >= minTime } ?: fits.last() }
                // The Skip button keeps its label while it fits beside what else the row holds.
                val besideSkip = if (skipped != null) m.buttonWidth(null, hasIcon = true) + 8f + m.textWidth(skippedText.orEmpty(), WidgetText.Caption).coerceAtMost(innerWidth / 3) else 0f
                val skipWithText = m.buttonWidth(skipLabel, hasIcon = true, fillWidth = !wide && skipped == null) + 8f + besideSkip <= innerWidth

                Column(GlanceModifier.fillMaxSize()) {
                    if (showHeader) {
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            WidgetIcon(if (display.kind == RingKind.NAP) R.drawable.widget_ic_nap else R.drawable.widget_ic_alarm, colors.readableAccent, size = 18.dp)
                            Spacer(GlanceModifier.width(6.dp))
                            WidgetLabel(title, WidgetText.Title, colors.onBackground, modifier = GlanceModifier.defaultWeight())
                            if (wide) WidgetLabel(day, WidgetText.Caption, colors.muted, align = TextAlign.End)
                        }
                    }
                    Column(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                        TimeRow(parts.digits, parts.amPm, fit)
                    }
                    if (lines > 0) WidgetLabel(details, WidgetText.Caption, colors.muted, maxLines = lines)
                    if (hasButtons) {
                        Spacer(GlanceModifier.height(8.dp))
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            when {
                                skipped != null -> {
                                    WidgetLabel(skippedText.orEmpty(), WidgetText.Caption, colors.muted, modifier = GlanceModifier.defaultWeight())
                                    WidgetButton(
                                        text = null,
                                        onClick = actionRunCallback<UndoSkipCallback>(actionParametersOf(WidgetActionKeys.AlarmId to skipped.alarmId)),
                                        icon = R.drawable.widget_ic_undo,
                                        kind = ButtonKind.Tonal,
                                        compact = true,
                                        description = context.getString(R.string.widget_undo_skip_cd, skippedText),
                                    )
                                    if (hasSkip) Spacer(GlanceModifier.width(8.dp))
                                    SkipButton(display, iconOnly = !skipWithText)
                                }
                                wide -> {
                                    Spacer(GlanceModifier.defaultWeight())
                                    SkipButton(display, iconOnly = !skipWithText)
                                }
                                else -> SkipButton(display, iconOnly = !skipWithText, fill = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

// Room kept free in the tall layouts so estimates a little off never cut the buttons (dp).
private const val SLACK_DP = 4f

/** The big time with AM/PM on its baseline. */
@Composable
private fun TimeRow(digits: String, amPm: String?, fit: TimeRowFit) {
    Row(verticalAlignment = Alignment.Bottom) {
        TimeText(digits, widgetColors.clock, fit.time)
        if (amPm != null) AmPmLabel(amPm, fit)
    }
}

@Composable
private fun SkipButton(display: NextAlarmDisplay.Upcoming, iconOnly: Boolean, fill: Boolean = false) {
    if (display.skip == SkipAction.NONE) return
    val context = LocalContext.current
    val turnOff = display.skip == SkipAction.TURN_OFF
    val label = context.getString(if (turnOff) R.string.widget_turn_off else R.string.widget_skip)
    WidgetButton(
        text = if (iconOnly) null else label,
        onClick = actionRunCallback<SkipNextCallback>(actionParametersOf(WidgetActionKeys.AlarmId to display.sourceId)),
        modifier = if (fill) GlanceModifier.fillMaxWidth() else GlanceModifier,
        icon = if (turnOff) R.drawable.widget_ic_alarm_off else R.drawable.widget_ic_skip,
        kind = ButtonKind.Primary,
        description = context.getString(if (turnOff) R.string.widget_turn_off_cd else R.string.widget_skip_cd),
        compact = true,
        fillWidth = fill,
    )
}

internal fun kindTitle(kind: RingKind): Int = when (kind) {
    RingKind.ALARM -> UiR.string.ui_next_alarm
    RingKind.NAP -> UiR.string.ui_next_nap
    RingKind.CALENDAR -> UiR.string.ui_next_calendar
    RingKind.LOCATION -> UiR.string.ui_next_location
    RingKind.TEST -> UiR.string.ui_next_test
    RingKind.TIMER -> UiR.string.ui_next_timer
}
