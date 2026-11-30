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

    /** Exact sizes: what fits is measured at the user's font size. */
    override val sizeMode: SizeMode = SizeMode.Exact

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
        /** The widget picker's preview size. */
        val WIDE = DpSize(300.dp, 48.dp)
    }
}

class NapWidgetReceiver : TickingWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NapWidget()
}

@Composable
internal fun NapContent(next: NextAlarm?, settings: AppSettings, now: Long, zone: ZoneId = ZoneId.systemDefault()) {
    val context = LocalContext.current
    val colors = widgetColors
    val style = widgetStyle
    val size = LocalSize.current
    val f = rememberWidgetFormatters(settings)
    val m = WidgetMeasure(context, style)
    val tall = size.height >= 100.dp
    val wide = size.width >= 300.dp
    val padding = if (tall) 14.dp else 10.dp
    val innerWidth = (size.width - padding * 2 - style.shadowX.dp - style.borderWidth.dp * 2).value
    val innerHeight = (size.height - padding * 2 - style.shadowY.dp - style.borderWidth.dp * 2).value
    val pendingAt = NapOptions.pendingNapAt(next, now)
    val title = context.getString(R.string.widget_nap_title)
    val status = pendingAt?.let { context.getString(R.string.widget_nap_rings_at, f.time.time(it, zone)) }
        ?: context.getString(R.string.widget_nap_hint)
    val description = "$title. $status"
    val minutes = NapOptions.WIDGET_MINUTES
    val lengths = minutes.map { f.duration.duration(it * 60_000L) }
    val numbers = minutes.map { f.time.number(it) }
    val buttonHeight = m.buttonHeight()

    // "10 min" while it fits the button, else just the number (TalkBack still hears "Nap for 10 minutes");
    // in a tight space the buttons lose padding, then text size.
    @Composable
    fun Buttons(modifier: GlanceModifier, rowWidth: Float, maxHeight: Float) {
        val each = (rowWidth - BUTTON_GAP_DP * (minutes.size - 1)) / minutes.size
        val labels = if (lengths.all { m.buttonWidth(it, hasIcon = false, fillWidth = true) <= each }) lengths else numbers
        val fit = m.buttonFit(labels, each, maxHeight)
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            minutes.forEachIndexed { index, length ->
                if (index > 0) Spacer(GlanceModifier.width(BUTTON_GAP_DP.dp))
                WidgetButton(
                    fillWidth = true,
                    text = labels[index],
                    onClick = actionRunCallback<StartNapCallback>(actionParametersOf(WidgetActionKeys.Minutes to length)),
                    modifier = GlanceModifier.defaultWeight(),
                    kind = if (length == NapOptions.QUICK_MINUTES) ButtonKind.Primary else ButtonKind.Tonal,
                    description = context.getString(R.string.widget_nap_start_cd, f.duration.duration(length * 60_000L, DurationStyle.LONG)),
                    compact = true,
                    fit = fit,
                )
            }
        }
    }

    WidgetFrame(onClick = openAppAction(context), description = description, padding = padding) {
        when {
            tall -> {
                // With large text: a nap that is set keeps its ring time (beside the icon, without
                // the title, if need be); the hint gives way first.
                val headerHeight = maxOf(20f, m.textHeight(WidgetText.Title, title)) + 2f
                val statusLines = if (m.textWidth(status, WidgetText.Caption) <= innerWidth) 1 else 2
                val pendingTime = pendingAt?.let { f.time.time(it, zone) }
                val choices = buildList {
                    add(NapHeader.TITLE to statusLines)
                    if (pendingTime == null) add(NapHeader.TITLE to 1) else add(NapHeader.RING_TIME to 0)
                    add(NapHeader.TITLE to 0)
                    add(NapHeader.NONE to 0)
                }
                fun above(header: NapHeader, lines: Int): Float = when (header) {
                    NapHeader.TITLE -> headerHeight
                    NapHeader.RING_TIME -> maxOf(20f, m.textHeight(WidgetText.Title, pendingTime.orEmpty())) + 2f
                    NapHeader.NONE -> 0f
                } + m.textHeight(WidgetText.Caption, status, lines)
                val (header, lines) = choices.firstOrNull { (header, lines) ->
                    above(header, lines) + buttonHeight + SLACK_DP <= innerHeight
                } ?: choices.last()
                Column(GlanceModifier.fillMaxSize()) {
                    if (header != NapHeader.NONE) {
                        val text = if (header == NapHeader.TITLE) title else pendingTime.orEmpty()
                        // The ring time drops the icon rather than be cut.
                        val icon = header == NapHeader.TITLE || 28f + m.textWidth(text, WidgetText.Title) <= innerWidth
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (icon) {
                                WidgetIcon(R.drawable.widget_ic_nap, colors.readableAccent, size = 20.dp)
                                Spacer(GlanceModifier.width(8.dp))
                            }
                            WidgetLabel(text, WidgetText.Title, if (header == NapHeader.TITLE) colors.onBackground else colors.readableAccent)
                        }
                        Spacer(GlanceModifier.height(2.dp))
                    }
                    if (lines > 0) WidgetLabel(status, WidgetText.Caption, if (pendingAt != null) colors.readableAccent else colors.muted, maxLines = lines)
                    Spacer(GlanceModifier.defaultWeight())
                    Buttons(GlanceModifier.fillMaxWidth(), innerWidth, maxHeight = minOf(buttonHeight, innerHeight - above(header, lines)))
                }
            }
            wide -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                val buttonsWidth = WIDE_BUTTONS_DP.coerceAtMost(innerWidth - 22f - 16f)
                WidgetIcon(R.drawable.widget_ic_nap, colors.readableAccent, size = 22.dp)
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.defaultWeight()) {
                    // Only the time fits here; TalkBack hears "Rings at …". With large text, one line.
                    val pendingTime = pendingAt?.let { f.time.time(it, zone) }
                    val both = pendingTime != null &&
                        m.textHeight(WidgetText.Title, title) + m.textHeight(WidgetText.Caption, pendingTime) <= innerHeight
                    if (pendingTime == null || both) WidgetLabel(title, WidgetText.Title, colors.onBackground)
                    if (pendingTime != null) WidgetLabel(pendingTime, WidgetText.Caption, colors.readableAccent)
                }
                Spacer(GlanceModifier.width(8.dp))
                Buttons(GlanceModifier.width(buttonsWidth.dp), buttonsWidth, maxHeight = innerHeight)
            }
            else -> Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                val statusHeight = m.textHeight(WidgetText.Caption, status)
                val showStatus = pendingAt != null && statusHeight + buttonHeight <= innerHeight
                if (showStatus) WidgetLabel(status, WidgetText.Caption, colors.readableAccent)
                Buttons(GlanceModifier.fillMaxWidth(), innerWidth, maxHeight = innerHeight - if (showStatus) statusHeight else 0f)
            }
        }
    }
}

/** What heads the tall nap widget: the title, or (large text, a nap set) the time it rings. */
private enum class NapHeader { TITLE, RING_TIME, NONE }

private const val BUTTON_GAP_DP = 6f
private const val WIDE_BUTTONS_DP = 212f

// Room kept free in the tall layout so estimates a little off never cut the buttons (dp).
private const val SLACK_DP = 4f
