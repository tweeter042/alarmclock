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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.Switch
import androidx.glance.appwidget.SwitchDefaults
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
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
import io.github.tweeter042.alarmclock.core.model.entity.AlarmGroup
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.widgets.R
import io.github.tweeter042.alarmclock.feature.widgets.refresh.TickingWidgetReceiver
import io.github.tweeter042.alarmclock.feature.widgets.model.AlarmToggleItem
import io.github.tweeter042.alarmclock.feature.widgets.model.AlarmToggleList
import io.github.tweeter042.alarmclock.feature.widgets.model.AlarmToggleMapper
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetTheme
import java.time.Instant
import java.time.ZoneId

/**
 * Alarm switches (2×2 up to 4×4): up to six alarms in the alarm list's order, each with its
 * switch — as many as fit, then "N more in the app". Tapping an alarm opens its editor, "+" makes
 * a new one. (No scrolling list: every launcher draws a plain column the same way.)
 */
class AlarmToggleWidget : GlanceAppWidget() {

    /** Exact sizes: as many rows as fit the widget. */
    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode = SizeMode.Responsive(setOf(PREVIEW))

    override val stateDefinition: GlanceStateDefinition<*>? = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.appGraph()
        val settingsFlow = graph.settingsFlow()
        val alarmsFlow = graph.alarmsFlow()
        val groupsFlow = graph.alarms.observeGroups().orDefault(emptyList(), "Groups")
        val initialSettings = firstOr(settingsFlow, AppSettings())
        val initialAlarms = firstOr(alarmsFlow, emptyList())
        val initialGroups = firstOr(groupsFlow, emptyList<AlarmGroup>())
        provideContent {
            val settings by settingsFlow.collectAsState(initialSettings)
            val alarms by alarmsFlow.collectAsState(initialAlarms)
            val groups by groupsFlow.collectAsState(initialGroups)
            val now = rememberWidgetNow(alarms, groups)
            val theme = remember(settings.appearance, settings.accessibility) { WidgetTheme.from(settings.appearance, settings.accessibility) }
            ProvideWidgetTheme(theme) { AlarmToggleContent(AlarmToggleMapper.map(alarms, groups, now), settings, now) }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val settings = WidgetSamples.settings(context)
        provideContent {
            val now = System.currentTimeMillis()
            ProvideWidgetTheme(WidgetTheme.from(settings.appearance, settings.accessibility)) {
                AlarmToggleContent(AlarmToggleMapper.map(WidgetSamples.alarms(LocalContext.current), emptyList(), now), settings, now)
            }
        }
    }

    companion object {
        val PREVIEW = DpSize(250.dp, 180.dp)
    }
}

class AlarmToggleWidgetReceiver : TickingWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AlarmToggleWidget()
}

@Composable
internal fun AlarmToggleContent(list: AlarmToggleList, settings: AppSettings, now: Long, zone: ZoneId = ZoneId.systemDefault()) {
    val context = LocalContext.current
    val colors = widgetColors
    val style = widgetStyle
    val size = LocalSize.current
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val title = context.getString(R.string.widget_toggles_title)
    val padding = 12f
    val innerHeight = size.height.value - padding * 2 - style.shadowY - style.borderWidth * 2
    // As many rows as fit under the header; if some alarms do not fit, a last line says how many.
    val rowHeight = ROW_DP * fontScale
    val available = innerHeight - HEADER_DP * fontScale
    val total = list.items.size + list.hiddenCount
    val fitsAll = (available / rowHeight).toInt()
    val shown = if (total <= fitsAll) list.items.size else ((available - MORE_DP * fontScale) / rowHeight).toInt().coerceAtLeast(1)
    val visible = list.items.take(shown.coerceIn(1, AlarmToggleMapper.MAX_ITEMS))
    val more = total - visible.size

    WidgetFrame(onClick = null, description = null, padding = padding.dp) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    GlanceModifier.defaultWeight().clickable(openAppAction(context)).semantics { contentDescription = context.getString(R.string.widget_open_app_cd) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WidgetIcon(R.drawable.widget_ic_alarm, colors.accent, size = 18.dp)
                    Spacer(GlanceModifier.width(6.dp))
                    WidgetLabel(title, WidgetText.Title, colors.onBackground)
                }
                WidgetButton(
                    text = null,
                    onClick = openIntentAction(MainIntents.newAlarm(context)),
                    icon = R.drawable.widget_ic_add,
                    kind = ButtonKind.Tonal,
                    description = context.getString(R.string.widget_new_alarm),
                    compact = true,
                )
            }
            if (list.isEmpty) {
                Column(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
                    WidgetLabel(context.getString(R.string.widget_toggles_empty), WidgetText.Body, colors.muted, align = TextAlign.Center)
                    Spacer(GlanceModifier.height(8.dp))
                    WidgetButton(
                        text = context.getString(R.string.widget_new_alarm),
                        onClick = openIntentAction(MainIntents.newAlarm(context)),
                        icon = R.drawable.widget_ic_alarm_add,
                        kind = ButtonKind.Primary,
                        compact = true,
                    )
                }
            } else {
                val f = rememberWidgetFormatters(settings)
                val nowZoned = Instant.ofEpochMilli(now).atZone(zone)
                val rowFit = TimeFit.fit(context, widgetTheme.spec.clockFont, "00:00", 200f, ROW_TIME_DP, maxDp = ROW_TIME_DP)
                visible.forEach { item ->
                    val parts = f.time.parts(item.time.hour, item.time.minute)
                    val status = when {
                        item.silencedByGroup -> context.getString(R.string.widget_group_off)
                        item.skipPending -> context.getString(R.string.widget_skips_next)
                        else -> null
                    }
                    val summary = listOfNotNull(item.label.takeIf { it.isNotBlank() }, status ?: f.repeat.summary(item.repeat, item.time, nowZoned))
                        .joinToString(" · ")
                    AlarmRow(item, parts.digits, parts.amPm, summary, f.time.time(item.time), rowFit)
                }
                if (more > 0) {
                    Box(GlanceModifier.fillMaxWidth().padding(top = 2.dp).clickable(openAppAction(context)), contentAlignment = Alignment.Center) {
                        WidgetLabel(
                            context.resources.getQuantityString(R.plurals.widget_toggles_more, more, more),
                            WidgetText.Caption,
                            colors.accent,
                            align = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmRow(item: AlarmToggleItem, digits: String, amPm: String?, summary: String, spokenTime: String, fit: TimeFitResult) {
    val context = LocalContext.current
    val colors = widgetColors
    val style = widgetStyle
    val on = item.enabled && !item.silencedByGroup
    val timeColor = if (on) colors.onSurface else colors.muted
    val description = listOf(spokenTime, summary).filter { it.isNotBlank() }.joinToString(", ")
    Column(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(
            GlanceModifier.fillMaxWidth()
                .background(colors.surface.provider)
                .cornerRadius(minOf(style.cornerRadius, 16f).dp)
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                GlanceModifier.defaultWeight()
                    .clickable(openIntentAction(MainIntents.openAlarm(context, item.id)))
                    .semantics { contentDescription = context.getString(R.string.widget_edit_alarm_cd, description) },
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    TimeText(digits, timeColor, fit)
                    if (amPm != null) AmPmLabel(amPm, fit)
                }
                if (summary.isNotBlank()) WidgetLabel(summary, WidgetText.Caption, colors.muted)
            }
            Switch(
                checked = item.enabled,
                onCheckedChange = actionRunCallback<ToggleAlarmCallback>(actionParametersOf(WidgetActionKeys.AlarmId to item.id)),
                modifier = GlanceModifier.semantics { contentDescription = context.getString(R.string.widget_toggle_cd, description) },
                // Switch colours must not be resource-backed: Material You roles are looked up now.
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary.resolved(context).provider,
                    uncheckedThumbColor = colors.muted.resolved(context).provider,
                    checkedTrackColor = colors.primary.resolved(context).provider,
                    uncheckedTrackColor = colors.outline.resolved(context).provider,
                ),
            )
        }
    }
}

// Heights at 100 % font size (dp).
private const val HEADER_DP = 44f
private const val ROW_DP = 60f
private const val MORE_DP = 22f
private const val ROW_TIME_DP = 28f
