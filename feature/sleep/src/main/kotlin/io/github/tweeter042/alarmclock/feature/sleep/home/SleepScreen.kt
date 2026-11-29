package io.github.tweeter042.alarmclock.feature.sleep.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.ProgressRing
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.service.SleepStageType
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.ui.format.TimeParts
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.permission.NotificationPermissionCard
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundCatalog
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundPlaybackState
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SoundStatus
import io.github.tweeter042.alarmclock.feature.sleep.ui.ButtonRow
import io.github.tweeter042.alarmclock.feature.sleep.ui.CardTitle
import io.github.tweeter042.alarmclock.feature.sleep.ui.LegendDot
import io.github.tweeter042.alarmclock.feature.sleep.ui.Pill
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepIcons
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepScaffold
import io.github.tweeter042.alarmclock.feature.sleep.ui.isLargeFont
import io.github.tweeter042.alarmclock.feature.sleep.ui.rememberSleepChartColors
import io.github.tweeter042.alarmclock.feature.sleep.ui.thaiSafe
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** What the Sleep tab can do. */
internal class SleepActions(
    val onOpenSounds: () -> Unit = {},
    val onOpenCalculator: () -> Unit = {},
    val onOpenBedtime: () -> Unit = {},
    val onOpenStats: () -> Unit = {},
    val onConnectHealth: () -> Unit = {},
    val onEditAlarm: (Long) -> Unit = {},
    val onOpenWatch: () -> Unit = {},
    val onStopSound: () -> Unit = {},
)

/**
 * The Sleep tab: tonight's sleep opportunity against the goal (ring chart), last night from
 * Health Connect with its stages, the Smart wake status with the watch, and the sleep tools.
 */
@Composable
internal fun SleepScreen(
    state: SleepUiState,
    actions: SleepActions,
    topActions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val f = rememberUiFormatters()
    val now = rememberNow(60_000L)
    val zone = rememberZone()
    val plan = TonightPlanner.plan(state.settings.bedtime, state.nextAlarm, now, zone)
    SleepScaffold(
        title = stringResource(R.string.sleep_title),
        subtitle = subtitle(plan, f, zone),
        onBack = null,
        modifier = modifier,
        testTag = SleepTestTags.HOME,
        actions = topActions,
    ) {
        if (state.playback.isActive) {
            item(key = "playing") { NowPlayingCard(state.playback, f, zone, onOpen = actions.onOpenSounds, onStop = actions.onStopSound) }
        }
        if (state.settings.bedtime.enabled) {
            item(key = "notifications") { NotificationPermissionCard() }
        }
        item(key = "tonight") { TonightCard(plan, f, zone, actions) }
        item(key = "last_night") { LastNightCard(state.lastNight, f, zone, actions.onConnectHealth) }
        item(key = "smart_wake") { SmartWakeCard(state, f, zone, actions) }
        item(key = "tools_header") { SectionHeader(stringResource(R.string.sleep_section_tools)) }
        item(key = "tools") { SleepTools(state, f, actions) }
    }
}

@Composable
private fun subtitle(plan: TonightPlan, f: UiFormatters, zone: ZoneId): String? {
    val bedtime = plan.bedtimeAt?.let { f.time.time(it, zone) }
    val wake = plan.wakeAt?.let { f.time.time(it, zone) }
    return when {
        bedtime != null && wake != null -> stringResource(R.string.sleep_subtitle_bedtime_alarm, bedtime, wake)
        bedtime != null -> stringResource(R.string.sleep_subtitle_bedtime, bedtime)
        wake != null -> stringResource(R.string.sleep_subtitle_alarm, wake)
        else -> null
    }
}

@Composable
private fun NowPlayingCard(playback: SoundPlaybackState, f: UiFormatters, zone: ZoneId, onOpen: () -> Unit, onStop: () -> Unit) {
    val tokens = AppTheme.tokens
    val name = stringResource(SoundCatalog.nameRes(playback.sound))
    val status = when {
        playback.status == SoundStatus.PAUSED -> stringResource(R.string.sleep_now_playing_paused)
        playback.endsAt != null -> stringResource(R.string.sleep_now_playing_stops, f.time.time(playback.endsAt, zone))
        else -> stringResource(R.string.sleep_now_playing_until)
    }
    AppCard(onClick = onOpen, modifier = Modifier.fillMaxWidth(), variant = AppCardVariant.Emphasis, onClickLabel = stringResource(R.string.sleep_sounds_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(SleepIcons.sound(playback.sound))
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f)) {
                val label = stringResource(R.string.sleep_now_playing)
                Text(label, style = tokens.typography.labelMedium.thaiSafe(label), color = LocalContentColor.current.copy(alpha = 0.8f))
                Text(name, style = tokens.typography.titleMedium.thaiSafe(name), color = LocalContentColor.current)
                Text(status, style = tokens.typography.bodySmall.thaiSafe(status), color = LocalContentColor.current.copy(alpha = 0.85f))
            }
            AppIconButton(AppIcons.Stop, contentDescription = stringResource(R.string.sleep_sounds_stop), onClick = onStop, variant = AppIconButtonVariant.Tonal)
        }
    }
}

@Composable
private fun TonightCard(plan: TonightPlan, f: UiFormatters, zone: ZoneId, actions: SleepActions) {
    val tokens = AppTheme.tokens
    val large = isLargeFont()
    AppCard(Modifier.fillMaxWidth()) {
        CardTitle(stringResource(R.string.sleep_tonight_title))
        Spacer(Modifier.height(tokens.spacing.md))
        val ring: @Composable () -> Unit = { OpportunityRing(plan, f) }
        val details: @Composable (Modifier) -> Unit = { m -> TonightDetails(plan, f, zone, m) }
        if (large) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ring()
                Spacer(Modifier.height(tokens.spacing.lg))
                details(Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ring()
                Spacer(Modifier.width(tokens.spacing.lg))
                details(Modifier.weight(1f))
            }
        }
        val status = tonightStatus(plan, f)
        Spacer(Modifier.height(tokens.spacing.md))
        Text(status, style = tokens.typography.bodyMedium.thaiSafe(status), color = LocalContentColor.current)
        if (plan.countedFromNow && plan.wakeAt != null) {
            val note = stringResource(R.string.sleep_tonight_from_now)
            Text(note, style = tokens.typography.bodySmall.thaiSafe(note), color = AppTheme.colors.onSurfaceVariant, modifier = Modifier.padding(top = tokens.spacing.xs))
        }
        if (plan.wakeAt == null || !plan.bedtimeEnabled) {
            ButtonRow(Modifier.padding(top = tokens.spacing.md)) {
                if (plan.wakeAt == null) {
                    AppButton(stringResource(R.string.sleep_tonight_plan_wake), onClick = actions.onOpenCalculator, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small, leadingIcon = AppIcons.AlarmAdd)
                }
                if (!plan.bedtimeEnabled) {
                    AppButton(stringResource(R.string.sleep_tonight_set_bedtime), onClick = actions.onOpenBedtime, variant = AppButtonVariant.Secondary, size = AppButtonSize.Small, leadingIcon = AppIcons.Bedtime)
                }
            }
        }
    }
}

@Composable
private fun OpportunityRing(plan: TonightPlan, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val goal = f.duration.duration(plan.goalMinutes * MINUTE)
    val opportunity = plan.opportunityMinutes?.let { f.duration.duration(it * MINUTE) }
    val percent = stringResource(R.string.sleep_percent, f.time.number((plan.goalProgress * 100).roundToInt()))
    val description = if (opportunity != null) {
        stringResource(R.string.sleep_tonight_ring_cd, opportunity, percent, goal)
    } else {
        stringResource(R.string.sleep_tonight_ring_none_cd, goal)
    }
    ProgressRing(
        progress = plan.goalProgress,
        size = if (isLargeFont()) RING_SIZE_LARGE else RING_SIZE,
        strokeWidth = 10.dp,
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        // Always one line each, shrinking to fit the ring (wide fonts, Thai, 200 % font size).
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 20.dp)) {
            val value = opportunity ?: stringResource(R.string.sleep_stats_none_value)
            val valueStyle = tokens.typography.titleMedium.thaiSafe(value)
            Text(
                text = value,
                style = valueStyle,
                color = LocalContentColor.current,
                textAlign = TextAlign.Center,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = valueStyle.fontSize.orDefault(18.sp), stepSize = 0.5.sp),
            )
            val caption = if (opportunity != null) percent else stringResource(R.string.sleep_tonight_no_alarm)
            val captionStyle = tokens.typography.labelMedium.thaiSafe(caption)
            Text(
                text = caption,
                style = captionStyle,
                color = AppTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = captionStyle.fontSize.orDefault(12.sp), stepSize = 0.5.sp),
            )
        }
    }
}

private fun TextUnit.orDefault(fallback: TextUnit): TextUnit = if (isSpecified) this else fallback

@Composable
private fun TonightDetails(plan: TonightPlan, f: UiFormatters, zone: ZoneId, modifier: Modifier) {
    val tokens = AppTheme.tokens
    Column(modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        DetailLine(
            icon = AppIcons.Bedtime,
            label = stringResource(R.string.sleep_tonight_bedtime),
            time = plan.bedtimeAt?.let { timeParts(it, zone, f) },
            fallback = stringResource(if (!plan.bedtimeEnabled) R.string.sleep_tonight_off else R.string.sleep_tonight_not_tonight),
        )
        DetailLine(
            icon = AppIcons.AlarmOn,
            label = plan.wakeLabel ?: stringResource(R.string.sleep_tonight_wake),
            time = plan.wakeAt?.let { timeParts(it, zone, f) },
            fallback = stringResource(R.string.sleep_tonight_no_alarm),
        )
    }
}

/** A time with its label; in 12-hour mode the AM/PM marker is set smaller after the digits. */
@Composable
private fun DetailLine(icon: ImageVector, label: String, time: TimeParts?, fallback: String) {
    val tokens = AppTheme.tokens
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(icon, contentDescription = null, tint = AppTheme.colors.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(tokens.spacing.md))
        Column {
            Text(label, style = tokens.typography.labelMedium.thaiSafe(label), color = AppTheme.colors.onSurfaceVariant, maxLines = 2)
            if (time == null) {
                Text(fallback, style = tokens.typography.titleMedium.thaiSafe(fallback), color = LocalContentColor.current)
            } else {
                FlowRow(itemVerticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                    Text(time.digits, style = tokens.typography.titleLarge, color = LocalContentColor.current, maxLines = 1)
                    val amPm = time.amPm
                    if (amPm != null) {
                        Text(amPm, style = tokens.typography.labelLarge.thaiSafe(amPm), color = LocalContentColor.current, maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun tonightStatus(plan: TonightPlan, f: UiFormatters): String {
    if (plan.opportunityMinutes == null) return stringResource(R.string.sleep_tonight_no_alarm_body)
    val goal = f.duration.duration(plan.goalMinutes * MINUTE)
    return if (plan.shortfallMinutes > 0) {
        stringResource(R.string.sleep_tonight_short, f.duration.duration(plan.shortfallMinutes * MINUTE), goal)
    } else {
        stringResource(R.string.sleep_tonight_meets_goal, goal)
    }
}

private fun timeParts(epochMillis: Long, zone: ZoneId, f: UiFormatters): TimeParts {
    val t = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime()
    return f.time.parts(t.hour, t.minute)
}

@Composable
private fun LastNightCard(state: LastNightState, f: UiFormatters, zone: ZoneId, onConnect: () -> Unit) {
    val tokens = AppTheme.tokens
    AppCard(Modifier.fillMaxWidth()) {
        val source = (state as? LastNightState.Ready)?.night?.source?.let { sourceName(it) }
        CardTitle(stringResource(R.string.sleep_last_night_title)) {
            if (source != null) {
                val text = stringResource(R.string.sleep_last_night_source, source)
                Text(text, style = tokens.typography.labelMedium.thaiSafe(text), color = AppTheme.colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(tokens.spacing.sm))
        when (state) {
            LastNightState.Loading -> AppLinearProgress(progress = null, modifier = Modifier.padding(vertical = tokens.spacing.md))
            LastNightState.NotConnected -> {
                Row(verticalAlignment = Alignment.Top) {
                    LeadingIcon(AppIcons.Health)
                    Spacer(Modifier.width(tokens.spacing.lg))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                        val title = stringResource(R.string.sleep_last_night_connect_title)
                        Text(title, style = tokens.typography.titleSmall.thaiSafe(title), color = LocalContentColor.current)
                        val body = stringResource(R.string.sleep_last_night_connect_body)
                        Text(body, style = tokens.typography.bodyMedium.thaiSafe(body), color = AppTheme.colors.onSurfaceVariant)
                    }
                }
                ButtonRow(Modifier.padding(top = tokens.spacing.md)) {
                    AppButton(stringResource(R.string.sleep_last_night_connect_action), onClick = onConnect, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small, leadingIcon = AppIcons.Link)
                }
            }
            LastNightState.Unavailable -> BodyLine(stringResource(R.string.sleep_last_night_unavailable))
            LastNightState.Error -> BodyLine(stringResource(R.string.sleep_last_night_error))
            LastNightState.NoData -> {
                val title = stringResource(R.string.sleep_last_night_none)
                Text(title, style = tokens.typography.titleSmall.thaiSafe(title), color = LocalContentColor.current)
                BodyLine(stringResource(R.string.sleep_last_night_none_body))
            }
            is LastNightState.Ready -> NightDetails(state.night, f, zone)
        }
    }
}

@Composable
private fun sourceName(packageName: String): String =
    if (packageName.startsWith(SAMSUNG_HEALTH_PACKAGE)) stringResource(R.string.sleep_source_samsung_health) else stringResource(R.string.sleep_source_health_connect)

@Composable
private fun BodyLine(text: String) {
    Text(text, style = AppTheme.typography.bodyMedium.thaiSafe(text), color = AppTheme.colors.onSurfaceVariant, modifier = Modifier.padding(top = AppTheme.spacing.xxs))
}

@Composable
private fun NightDetails(night: NightSummary, f: UiFormatters, zone: ZoneId) {
    val tokens = AppTheme.tokens
    val asleep = stringResource(R.string.sleep_last_night_asleep, f.duration.duration(night.asleepMinutes * MINUTE))
    Text(asleep, style = tokens.typography.headlineSmall.thaiSafe(asleep), color = LocalContentColor.current)
    val span = stringResource(R.string.sleep_last_night_span, f.time.time(night.start, zone), f.time.time(night.end, zone))
    Text(span, style = tokens.typography.bodyMedium, color = AppTheme.colors.onSurfaceVariant)
    if (night.stages.isNotEmpty()) {
        Spacer(Modifier.height(tokens.spacing.md))
        StageBar(night, f)
        Spacer(Modifier.height(tokens.spacing.sm))
        StageLegend(night, f)
    }
}

/** The night as a horizontal bar of coloured stage segments, in time order. */
@Composable
private fun StageBar(night: NightSummary, f: UiFormatters) {
    val colors = rememberSleepChartColors()
    val entries = night.stageMinutes.map { (stage, minutes) -> stageEntry(stage, minutes, f) }
        .joinToString(stringResource(R.string.sleep_stats_list_separator))
    val description = stringResource(R.string.sleep_stages_cd, entries)
    val span = (night.end - night.start).coerceAtLeast(1L).toFloat()
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(STAGE_BAR_HEIGHT)
            .clip(AppTheme.shapes.track)
            .semantics { contentDescription = description },
    ) {
        drawRect(colors.unknown.copy(alpha = 0.35f))
        for (stage in night.stages) {
            val x0 = (stage.start - night.start) / span * size.width
            val x1 = (stage.end - night.start) / span * size.width
            if (x1 <= x0) continue
            drawRect(colors.stage(stage.stage), topLeft = Offset(x0, 0f), size = Size((x1 - x0).coerceAtLeast(1f), size.height))
        }
    }
}

@Composable
private fun stageEntry(stage: SleepStageType, minutes: Int, f: UiFormatters): String =
    stringResource(R.string.sleep_stage_entry_cd, stageName(stage), f.duration.duration(minutes * MINUTE))

@Composable
private fun StageLegend(night: NightSummary, f: UiFormatters) {
    val tokens = AppTheme.tokens
    val colors = rememberSleepChartColors()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
    ) {
        for ((stage, minutes) in night.stageMinutes) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LegendDot(colors.stage(stage))
                Spacer(Modifier.width(tokens.spacing.xs))
                val text = stageEntry(stage, minutes, f)
                Text(text, style = tokens.typography.labelMedium.thaiSafe(text), color = AppTheme.colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun stageName(stage: SleepStageType): String = stringResource(
    when (stage) {
        SleepStageType.AWAKE -> R.string.sleep_stage_awake
        SleepStageType.LIGHT -> R.string.sleep_stage_light
        SleepStageType.DEEP -> R.string.sleep_stage_deep
        SleepStageType.REM -> R.string.sleep_stage_rem
        SleepStageType.SLEEPING -> R.string.sleep_stage_sleeping
        SleepStageType.OUT_OF_BED -> R.string.sleep_stage_out_of_bed
        SleepStageType.UNKNOWN -> R.string.sleep_stage_unknown
    },
)

@Composable
private fun SmartWakeCard(state: SleepUiState, f: UiFormatters, zone: ZoneId, actions: SleepActions) {
    val tokens = AppTheme.tokens
    val alarm = state.nextAlarmConfig
    val next = state.nextAlarm
    val smart = alarm?.smartWake
    val on = smart?.enabled == true
    val watch = state.watches.sortedByDescending { it.nearby }.firstOrNull()
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(AppIcons.Watch)
            Spacer(Modifier.width(tokens.spacing.lg))
            Column(Modifier.weight(1f)) {
                val title = stringResource(R.string.sleep_smart_title)
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
                val watchLine = watchLine(watch)
                Text(watchLine, style = tokens.typography.bodySmall.thaiSafe(watchLine), color = AppTheme.colors.onSurfaceVariant)
            }
            if (alarm != null) {
                Spacer(Modifier.width(tokens.spacing.sm))
                Pill(stringResource(if (on) R.string.sleep_smart_status_on else R.string.sleep_smart_status_off), emphasized = on)
            }
        }
        val body = when {
            alarm == null || next == null -> stringResource(R.string.sleep_smart_no_alarm)
            on -> stringResource(R.string.sleep_smart_on, f.duration.duration(smart!!.windowMinutes * MINUTE), f.time.time(next.triggerAt, zone))
            else -> stringResource(R.string.sleep_smart_off)
        }
        Spacer(Modifier.height(tokens.spacing.md))
        Text(body, style = tokens.typography.bodyMedium.thaiSafe(body), color = LocalContentColor.current)
        val hint = when {
            !on -> null
            smart?.source == SmartWakeSource.PHONE -> stringResource(R.string.sleep_smart_phone_source)
            watch?.nearby != true -> stringResource(R.string.sleep_smart_watch_needed)
            else -> null
        }
        if (hint != null) {
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = tokens.spacing.sm)) {
                Icon(AppIcons.Info, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(tokens.spacing.sm))
                Text(hint, style = tokens.typography.bodySmall.thaiSafe(hint), color = AppTheme.colors.onSurfaceVariant)
            }
        }
        ButtonRow(Modifier.padding(top = tokens.spacing.md)) {
            if (alarm != null) {
                AppButton(stringResource(R.string.sleep_smart_edit_alarm), onClick = { actions.onEditAlarm(alarm.id) }, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small, leadingIcon = AppIcons.Edit)
            }
            AppButton(stringResource(R.string.sleep_smart_watch_settings), onClick = actions.onOpenWatch, variant = AppButtonVariant.Secondary, size = AppButtonSize.Small, leadingIcon = AppIcons.Watch)
        }
    }
}

@Composable
private fun watchLine(watch: WearNode?): String = when {
    watch == null -> stringResource(R.string.sleep_smart_watch_none)
    watch.nearby -> stringResource(R.string.sleep_smart_watch_connected, watch.displayName)
    else -> stringResource(R.string.sleep_smart_watch_not_nearby, watch.displayName)
}

@Composable
private fun SleepTools(state: SleepUiState, f: UiFormatters, actions: SleepActions) {
    val bedtime = state.settings.bedtime
    val tools = listOf(
        Tool(SleepIcons.sound(state.settings.sleepSounds.lastSound), stringResource(R.string.sleep_action_sounds), stringResource(R.string.sleep_action_sounds_hint), actions.onOpenSounds),
        Tool(AppIcons.Math, stringResource(R.string.sleep_action_calculator), stringResource(R.string.sleep_action_calculator_hint), actions.onOpenCalculator),
        Tool(
            AppIcons.Bedtime,
            stringResource(R.string.sleep_action_bedtime),
            if (bedtime.enabled) stringResource(R.string.sleep_action_bedtime_on, f.time.time(bedtime.time)) else stringResource(R.string.sleep_action_bedtime_off),
            actions.onOpenBedtime,
        ),
        Tool(SleepIcons.Stats, stringResource(R.string.sleep_action_stats), stringResource(R.string.sleep_action_stats_hint), actions.onOpenStats),
    )
    val spacing = AppTheme.spacing
    val columns = if (isLargeFont()) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(spacing.gutter)) {
        tools.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(spacing.gutter)) {
                row.forEach { tool -> ToolTile(tool, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

private class Tool(val icon: ImageVector, val title: String, val hint: String, val onClick: () -> Unit)

@Composable
private fun ToolTile(tool: Tool, modifier: Modifier) {
    val tokens = AppTheme.tokens
    AppCard(onClick = tool.onClick, modifier = modifier) {
        LeadingIcon(tool.icon)
        Spacer(Modifier.height(tokens.spacing.md))
        Text(tool.title, style = tokens.typography.titleSmall.thaiSafe(tool.title), color = LocalContentColor.current)
        Text(tool.hint, style = tokens.typography.bodySmall.thaiSafe(tool.hint), color = AppTheme.colors.onSurfaceVariant)
    }
}

private const val MINUTE = 60_000L
private const val SAMSUNG_HEALTH_PACKAGE = "com.sec.android.app.shealth"
private val RING_SIZE = 144.dp
private val RING_SIZE_LARGE = 200.dp
private val STAGE_BAR_HEIGHT = 26.dp
