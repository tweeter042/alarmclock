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
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.text.TextAlign
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.format.TimeParts
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.refresh.TickingWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetTheme
import java.time.Instant
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.ui.R as UiR

/**
 * Clock (2×1 up to 4×2): the live time (a TextClock the launcher keeps current, in the theme's
 * clock font), the date in the app language and the next alarm. With Thai numerals the app draws
 * the time itself and redraws it every minute. Tapping the time opens the world clock, tapping
 * the alarm line opens the alarm list.
 */
class ClockWidget : GlanceAppWidget() {

    /** Exact sizes: the clock is measured to fill the widget (portrait and landscape sizes). */
    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode = SizeMode.Responsive(setOf(PREVIEW_WIDE, PREVIEW_LARGE))

    override val stateDefinition: GlanceStateDefinition<*>? = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.appGraph()
        val settingsFlow = graph.settingsFlow()
        val initialSettings = firstOr(settingsFlow, AppSettings())
        provideContent {
            val settings by settingsFlow.collectAsState(initialSettings)
            val next by graph.engine.nextAlarm.collectAsState()
            val now = rememberWidgetNow(next)
            val theme = remember(settings.appearance, settings.accessibility) { WidgetTheme.from(settings.appearance, settings.accessibility) }
            ProvideWidgetTheme(theme) { ClockContent(settings, next, now) }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val settings = WidgetSamples.settings(context)
        provideContent {
            val now = System.currentTimeMillis()
            ProvideWidgetTheme(WidgetTheme.from(settings.appearance, settings.accessibility)) {
                ClockContent(settings, WidgetSamples.next(LocalContext.current, now), now)
            }
        }
    }

    companion object {
        val PREVIEW_WIDE = DpSize(250.dp, 64.dp)
        val PREVIEW_LARGE = DpSize(250.dp, 130.dp)
    }
}

class ClockWidgetReceiver : TickingWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ClockWidget()
}

/** True when the launcher's TextClock can show the time (it cannot draw Thai numerals). */
internal fun usesLiveClock(settings: AppSettings): Boolean = settings.region.numerals == NumeralStyle.ARABIC

@Composable
internal fun ClockContent(settings: AppSettings, next: NextAlarm?, now: Long, zone: ZoneId = ZoneId.systemDefault()) {
    val context = LocalContext.current
    val colors = widgetColors
    val style = widgetStyle
    val size = LocalSize.current
    val f = rememberWidgetFormatters(settings)
    val tall = size.height >= 100.dp
    val wide = size.width >= 190.dp
    val today = Instant.ofEpochMilli(now).atZone(zone)
    val date = f.time.dateLong(today.toLocalDate(), withYear = false)
    val use24h = when (settings.region.timeFormat) {
        TimeFormatPref.SYSTEM -> null
        TimeFormatPref.H12 -> false
        TimeFormatPref.H24 -> true
    }
    val nextText = next?.takeIf { it.triggerAt > now }?.let { f.time.dayAndTime(it.triggerAt, zone, now) }
    val openClock = openIntentAction(MainIntents.openRoute(context, MainIntents.ROUTE_WORLD_CLOCK))
    val openAlarms = openAppAction(context)
    val description = listOfNotNull(
        f.time.time(today.toLocalTime()),
        date,
        nextText?.let { context.getString(R.string.widget_clock_next_cd, it) },
    ).joinToString(", ")
    val padding = if (tall) 14.dp else 10.dp
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val innerWidth = (size.width - padding * 2 - style.shadowX.dp - style.borderWidth.dp * 2).value
    val innerHeight = (size.height - padding * 2 - style.shadowY.dp - style.borderWidth.dp * 2).value
    val clock = ClockFace(settings, use24h, android.text.format.DateFormat.is24HourFormat(context), f.time.parts(today.hour, today.minute))

    WidgetFrame(onClick = openClock, description = description, padding = padding) {
        when {
            tall -> Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                ClockTime(clock, innerWidth, innerHeight - 40f * fontScale - 4f)
                WidgetLabel(date, WidgetText.Body, colors.onBackground, align = TextAlign.Center)
                Spacer(GlanceModifier.height(4.dp))
                NextLine(nextText, openAlarms, TextAlign.Center)
            }
            wide -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.CenterStart) {
                    ClockTime(clock, innerWidth * 0.55f, innerHeight)
                }
                Spacer(GlanceModifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    WidgetLabel(date, WidgetText.Caption, colors.onBackground, align = TextAlign.End)
                    NextLine(nextText, openAlarms, TextAlign.End)
                }
            }
            else -> Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                ClockTime(clock, innerWidth, innerHeight - 17f * fontScale)
                WidgetLabel(date, WidgetText.Caption, colors.muted, align = TextAlign.Center)
            }
        }
    }
}

/** How the clock is drawn: the launcher's TextClock, or (Thai numerals) the app's own text. */
private class ClockFace(
    settings: AppSettings,
    /** Forced 12/24-hour clock, or null to follow the system (the TextClock does that by itself). */
    val use24h: Boolean?,
    systemUses24h: Boolean,
    val parts: TimeParts,
) {
    val live: Boolean = usesLiveClock(settings)

    /** AM/PM is shown with a 12-hour clock. */
    val amPm: Boolean = if (live) !(use24h ?: systemUses24h) else parts.amPm != null

    /** The widest text the live clock shows; the drawn time measures itself. */
    val sample: String = if (live) "00:00" else parts.digits
}

@Composable
private fun ClockTime(clock: ClockFace, maxWidth: Float, maxHeight: Float) {
    val context = LocalContext.current
    val colors = widgetColors
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val amPmWidth = if (clock.amPm) 30f * fontScale else 0f
    val fit = TimeFit.fit(context, widgetTheme.spec.clockFont, clock.sample, maxWidth - amPmWidth, maxHeight, maxDp = 120f)
    Row(verticalAlignment = Alignment.Bottom) {
        if (clock.live) {
            LiveClock(colors.clock, fit, clock.use24h)
            if (clock.amPm) {
                val lift = (fit.descentDp - 4f * fontScale).coerceAtLeast(0f)
                LiveAmPm(colors.muted, clock.use24h, sizeSp = 14f, modifier = GlanceModifier.padding(start = 4.dp, bottom = lift.dp))
            }
        } else {
            TimeText(clock.parts.digits, colors.clock, fit)
            clock.parts.amPm?.let { AmPmLabel(it, fit) }
        }
    }
}

@Composable
private fun NextLine(nextText: String?, open: Action, align: TextAlign?) {
    val context = LocalContext.current
    val colors = widgetColors
    Row(GlanceModifier.clickable(open), verticalAlignment = Alignment.CenterVertically) {
        WidgetIcon(if (nextText != null) R.drawable.widget_ic_alarm else R.drawable.widget_ic_alarm_off, colors.accent, size = 14.dp)
        Spacer(GlanceModifier.width(4.dp))
        WidgetLabel(nextText ?: context.getString(UiR.string.ui_no_alarms_title), WidgetText.Caption, colors.muted, align = align)
    }
}
