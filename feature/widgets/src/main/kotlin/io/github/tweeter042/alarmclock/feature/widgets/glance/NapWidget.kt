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
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.refresh.TickingWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.model.NapOptions
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetTheme
import java.time.ZoneId

/** Nap (2×1 up to 4×2): 10, 20 and 30 minute buttons; shows when a nap that is set will ring. */
class NapWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, WIDE, TALL, LARGE))

    override val previewSizeMode = SizeMode.Responsive(setOf(WIDE))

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
            ProvideWidgetTheme(theme) { NapContent(next, settings, now) }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val settings = WidgetSamples.settings(context)
        provideContent {
            ProvideWidgetTheme(WidgetTheme.from(settings.appearance, settings.accessibility)) {
                NapContent(null, settings, System.currentTimeMillis())
            }
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 48.dp)
        val MEDIUM = DpSize(190.dp, 48.dp)
        val WIDE = DpSize(300.dp, 48.dp)
        val TALL = DpSize(110.dp, 110.dp)
        val LARGE = DpSize(300.dp, 110.dp)
    }
}

class NapWidgetReceiver : TickingWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NapWidget()
}

@Composable
internal fun NapContent(next: NextAlarm?, settings: AppSettings, now: Long, zone: ZoneId = ZoneId.systemDefault()) {
    val context = LocalContext.current
    val colors = widgetColors
    val size = LocalSize.current
    val f = rememberWidgetFormatters(settings)
    val tall = size.height >= 100.dp
    val wide = size.width >= 300.dp
    // Narrow widgets show just the numbers (TalkBack still hears "Nap for 10 minutes").
    val numbersOnly = size.width < 190.dp
    val pendingAt = NapOptions.pendingNapAt(next, now)
    val title = context.getString(R.string.widget_nap_title)
    val status = pendingAt?.let { context.getString(R.string.widget_nap_rings_at, f.time.time(it, zone)) }
        ?: context.getString(R.string.widget_nap_hint)
    val description = "$title. $status"

    @Composable
    fun Buttons(modifier: GlanceModifier) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            NapOptions.WIDGET_MINUTES.forEachIndexed { index, minutes ->
                if (index > 0) Spacer(GlanceModifier.width(6.dp))
                WidgetButton(
                    fillWidth = true,
                    text = if (numbersOnly) f.time.number(minutes) else f.duration.duration(minutes * 60_000L),
                    onClick = actionRunCallback<StartNapCallback>(actionParametersOf(WidgetActionKeys.Minutes to minutes)),
                    modifier = GlanceModifier.defaultWeight(),
                    kind = if (minutes == NapOptions.QUICK_MINUTES) ButtonKind.Primary else ButtonKind.Tonal,
                    description = context.getString(R.string.widget_nap_start_cd, f.duration.duration(minutes * 60_000L, DurationStyle.LONG)),
                    compact = true,
                )
            }
        }
    }

    WidgetFrame(onClick = openAppAction(context), description = description, padding = if (tall) 14.dp else 10.dp) {
        when {
            tall -> Column(GlanceModifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WidgetIcon(R.drawable.widget_ic_nap, colors.accent, size = 20.dp)
                    Spacer(GlanceModifier.width(8.dp))
                    WidgetLabel(title, WidgetText.Title, colors.onBackground)
                }
                Spacer(GlanceModifier.height(2.dp))
                WidgetLabel(status, WidgetText.Caption, if (pendingAt != null) colors.accent else colors.muted, maxLines = 2)
                Spacer(GlanceModifier.defaultWeight())
                Buttons(GlanceModifier.fillMaxWidth())
            }
            wide -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                WidgetIcon(R.drawable.widget_ic_nap, colors.accent, size = 22.dp)
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.defaultWeight()) {
                    WidgetLabel(title, WidgetText.Title, colors.onBackground)
                    // Only the time fits here; TalkBack hears "Rings at …".
                    if (pendingAt != null) WidgetLabel(f.time.time(pendingAt, zone), WidgetText.Caption, colors.accent)
                }
                Spacer(GlanceModifier.width(8.dp))
                Buttons(GlanceModifier.width(212.dp))
            }
            else -> Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                if (pendingAt != null) WidgetLabel(status, WidgetText.Caption, colors.accent)
                Buttons(GlanceModifier.fillMaxWidth())
            }
        }
    }
}
