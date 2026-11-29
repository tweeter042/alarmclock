package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppDivider
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsNavRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.PaletteSwatches
import io.github.tweeter042.alarmclock.core.designsystem.preview.ThemePreviewCard
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingConfig
import io.github.tweeter042.alarmclock.core.model.alarm.BriefingTiming
import io.github.tweeter042.alarmclock.core.model.alarm.SmartWakeSource
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.ui.LocalAppSettings
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmRules
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorAction
import io.github.tweeter042.alarmclock.feature.alarms.model.EditorSection
import io.github.tweeter042.alarmclock.feature.alarms.ui.descriptionRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.labelRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.thaiSafe
import io.github.tweeter042.alarmclock.feature.connected.MusicAppPicker
import io.github.tweeter042.alarmclock.feature.connected.SmartThingsDevicePicker
import io.github.tweeter042.alarmclock.feature.connected.SmartThingsScenePicker
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

/** Navigation the helpers section needs. */
internal class HelperLinks(
    val onOpenWatchSetup: () -> Unit,
    val onOpenSmartThingsSetup: () -> Unit,
)

/**
 * Section 9: awake check, smart wake, sunrise (screen and SmartThings lights), the spoken morning
 * briefing, weather adjustment and SmartThings scenes.
 */
@Composable
internal fun HelpersSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    links: HelperLinks,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val alarm = editor.alarm
    val formatters = rememberUiFormatters()
    val spacing = AppTheme.spacing
    EditorSectionCard(
        section = EditorSection.HELPERS,
        summary = sectionSummary(EditorSection.HELPERS, state, now),
        expanded = editor.isExpanded(EditorSection.HELPERS),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.HELPERS)) },
        issues = state.issuesIn(EditorSection.HELPERS),
        modifier = modifier,
    ) {
        // Are you awake?
        val awake = alarm.awakeCheck
        HelperBlock(
            title = stringResource(R.string.alarms_awake),
            summary = stringResource(R.string.alarms_awake_summary),
            icon = AppIcons.CheckCircle,
            checked = awake.enabled,
            onCheckedChange = { onAction(EditorAction.UpdateAwakeCheck(awake.copy(enabled = it))) },
            showDivider = false,
        ) {
            IntSlider(
                label = stringResource(R.string.alarms_awake_delay),
                value = awake.delayMinutes,
                range = AlarmRules.AWAKE_DELAY_MINUTES,
                onValueChange = { onAction(EditorAction.UpdateAwakeCheck(awake.copy(delayMinutes = it))) },
                valueLabel = { formatters.minutes(it) },
            )
            FieldLabel(stringResource(R.string.alarms_awake_response))
            ChipChoice(
                options = AlarmRules.AWAKE_RESPONSE_SECONDS,
                selected = { it == awake.responseSeconds },
                label = { formatters.seconds(it) },
                onSelect = { onAction(EditorAction.UpdateAwakeCheck(awake.copy(responseSeconds = it))) },
            )
        }

        // Smart wake.
        val smart = alarm.smartWake
        HelperBlock(
            title = stringResource(R.string.alarms_smart_wake),
            summary = stringResource(R.string.alarms_smart_wake_summary),
            icon = AppIcons.Sensors,
            checked = smart.enabled,
            onCheckedChange = { onAction(EditorAction.UpdateSmartWake(smart.copy(enabled = it))) },
        ) {
            IntSlider(
                label = stringResource(R.string.alarms_smart_wake_window),
                value = smart.windowMinutes,
                range = AlarmRules.SMART_WAKE_WINDOW,
                step = 5,
                onValueChange = { onAction(EditorAction.UpdateSmartWake(smart.copy(windowMinutes = it))) },
                valueLabel = { stringResource(R.string.alarms_smart_wake_window_value, formatters.minutes(it)) },
            )
            SegmentedChoice(
                label = stringResource(R.string.alarms_smart_wake_source),
                options = SmartWakeSource.entries,
                selected = smart.source,
                optionLabel = { stringResource(if (it == SmartWakeSource.WATCH) R.string.alarms_smart_wake_watch else R.string.alarms_smart_wake_phone) },
                onSelect = { onAction(EditorAction.UpdateSmartWake(smart.copy(source = it))) },
            )
            if (smart.source == SmartWakeSource.WATCH) {
                SettingsNavRow(title = stringResource(R.string.alarms_smart_wake_setup), onClick = links.onOpenWatchSetup, icon = AppIcons.Watch)
            }
        }

        // Sunrise.
        val sunrise = alarm.sunrise
        HelperBlock(
            title = stringResource(R.string.alarms_sunrise),
            summary = stringResource(R.string.alarms_sunrise_summary),
            icon = AppIcons.Sunrise,
            checked = sunrise.enabled,
            onCheckedChange = { onAction(EditorAction.UpdateSunrise(sunrise.copy(enabled = it))) },
        ) {
            FieldLabel(stringResource(R.string.alarms_sunrise_duration))
            ChipChoice(
                options = AlarmRules.SUNRISE_MINUTES,
                selected = { it == sunrise.durationMinutes },
                label = { formatters.minutes(it) },
                onSelect = { onAction(EditorAction.UpdateSunrise(sunrise.copy(durationMinutes = it))) },
            )
            SettingsSwitchRow(
                title = stringResource(R.string.alarms_sunrise_screen),
                checked = sunrise.useScreen,
                onCheckedChange = { onAction(EditorAction.UpdateSunrise(sunrise.copy(useScreen = it))) },
            )
            SettingsSwitchRow(
                title = stringResource(R.string.alarms_sunrise_lights),
                checked = sunrise.useLights,
                onCheckedChange = { onAction(EditorAction.UpdateSunrise(sunrise.copy(useLights = it))) },
            )
            if (sunrise.useLights) {
                SmartThingsDevicePicker(
                    selectedDeviceIds = sunrise.lightDeviceIds,
                    requiredCapability = SUNRISE_CAPABILITY,
                    onChange = { onAction(EditorAction.UpdateSunrise(sunrise.copy(lightDeviceIds = it))) },
                    onOpenSetup = links.onOpenSmartThingsSetup,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.xs),
                )
                IntSlider(
                    label = stringResource(R.string.alarms_sunrise_brightness),
                    value = sunrise.maxBrightnessPercent,
                    range = AlarmRules.SUNRISE_BRIGHTNESS,
                    step = 10,
                    onValueChange = { onAction(EditorAction.UpdateSunrise(sunrise.copy(maxBrightnessPercent = it))) },
                    valueLabel = { stringResource(R.string.alarms_percent, formatters.time.number(it)) },
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.alarms_sunrise_warm),
                    checked = sunrise.warmToCool,
                    onCheckedChange = { onAction(EditorAction.UpdateSunrise(sunrise.copy(warmToCool = it))) },
                    summary = stringResource(R.string.alarms_sunrise_warm_summary),
                )
            }
        }

        // Morning briefing (text to speech).
        val briefing = alarm.briefing
        HelperBlock(
            title = stringResource(R.string.alarms_briefing),
            summary = stringResource(R.string.alarms_briefing_summary),
            icon = AppIcons.Speaker,
            checked = briefing.enabled,
            onCheckedChange = { onAction(EditorAction.UpdateBriefing(briefing.copy(enabled = it))) },
        ) {
            SegmentedChoice(
                label = stringResource(R.string.alarms_briefing_timing),
                options = BriefingTiming.entries,
                selected = briefing.timing,
                optionLabel = { stringResource(if (it == BriefingTiming.DURING_RING) R.string.alarms_briefing_during else R.string.alarms_briefing_after) },
                onSelect = { onAction(EditorAction.UpdateBriefing(briefing.copy(timing = it))) },
            )
            FieldLabel(stringResource(R.string.alarms_briefing_include))
            ChipChoice(
                options = BriefingPart.entries,
                selected = { it.isOn(briefing) },
                label = { stringResource(it.labelRes) },
                onSelect = { onAction(EditorAction.UpdateBriefing(it.toggle(briefing))) },
            )
            IntSlider(
                label = stringResource(R.string.alarms_briefing_rate),
                value = briefing.speechRatePercent,
                range = AlarmRules.SPEECH_RATE_PERCENT,
                step = 10,
                onValueChange = { onAction(EditorAction.UpdateBriefing(briefing.copy(speechRatePercent = it))) },
                valueLabel = { stringResource(R.string.alarms_briefing_rate_value, formatters.time.localize(String.format(Locale.ROOT, "%.1f", it / 100f))) },
            )
        }

        // Weather adjustment.
        val weather = alarm.weatherAdjust
        HelperBlock(
            title = stringResource(R.string.alarms_weather),
            summary = stringResource(R.string.alarms_weather_summary),
            icon = AppIcons.Rain,
            checked = weather.enabled,
            onCheckedChange = { onAction(EditorAction.UpdateWeatherAdjust(weather.copy(enabled = it))) },
        ) {
            FieldLabel(stringResource(R.string.alarms_weather_conditions))
            ChipChoice(
                options = AlarmRules.WEATHER_CHOICES,
                selected = { it in weather.conditions },
                label = { stringResource(it.labelRes()) },
                onSelect = { condition ->
                    val conditions = if (condition in weather.conditions) weather.conditions - condition else weather.conditions + condition
                    onAction(EditorAction.UpdateWeatherAdjust(weather.copy(conditions = conditions)))
                },
            )
            IntSlider(
                label = stringResource(R.string.alarms_weather_earlier),
                value = weather.minutesEarlier,
                range = AlarmRules.WEATHER_MINUTES_EARLIER,
                step = 5,
                onValueChange = { onAction(EditorAction.UpdateWeatherAdjust(weather.copy(minutesEarlier = it))) },
                valueLabel = { formatters.minutes(it) },
            )
        }

        // SmartThings scenes.
        AppDivider(Modifier.padding(horizontal = spacing.lg))
        val home = alarm.smartHome
        FieldLabel(stringResource(R.string.alarms_scenes_on_ring))
        SmartThingsScenePicker(
            selectedSceneId = home.onRingSceneId,
            onSelected = { scene -> onAction(EditorAction.UpdateSmartHome(home.copy(onRingSceneId = scene?.id, onRingSceneName = scene?.name))) },
            onOpenSetup = links.onOpenSmartThingsSetup,
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.xs),
        )
        FieldLabel(stringResource(R.string.alarms_scenes_on_dismiss))
        SmartThingsScenePicker(
            selectedSceneId = home.onDismissSceneId,
            onSelected = { scene -> onAction(EditorAction.UpdateSmartHome(home.copy(onDismissSceneId = scene?.id, onDismissSceneName = scene?.name))) },
            onOpenSetup = links.onOpenSmartThingsSetup,
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.xs),
        )
    }
}

/** What the briefing reads out. */
private enum class BriefingPart(val labelRes: Int) {
    TIME(R.string.alarms_briefing_time),
    DATE(R.string.alarms_briefing_date),
    WEATHER(R.string.alarms_briefing_weather),
    CALENDAR(R.string.alarms_briefing_calendar),
    LABEL(R.string.alarms_briefing_label),
    QUOTE(R.string.alarms_briefing_quote),
    ;

    fun isOn(b: BriefingConfig): Boolean = when (this) {
        TIME -> b.includeTime
        DATE -> b.includeDate
        WEATHER -> b.includeWeather
        CALENDAR -> b.includeCalendar
        LABEL -> b.includeLabel
        QUOTE -> b.includeQuote
    }

    fun toggle(b: BriefingConfig): BriefingConfig = when (this) {
        TIME -> b.copy(includeTime = !b.includeTime)
        DATE -> b.copy(includeDate = !b.includeDate)
        WEATHER -> b.copy(includeWeather = !b.includeWeather)
        CALENDAR -> b.copy(includeCalendar = !b.includeCalendar)
        LABEL -> b.copy(includeLabel = !b.includeLabel)
        QUOTE -> b.copy(includeQuote = !b.includeQuote)
    }
}

/** Section 10: open an app (e.g. a music playlist), the morning routine and the briefing card. */
@Composable
internal fun AfterDismissSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val after = editor.alarm.afterDismiss
    EditorSectionCard(
        section = EditorSection.AFTER_DISMISS,
        summary = sectionSummary(EditorSection.AFTER_DISMISS, state, now),
        expanded = editor.isExpanded(EditorSection.AFTER_DISMISS),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.AFTER_DISMISS)) },
        issues = state.issuesIn(EditorSection.AFTER_DISMISS),
        modifier = modifier,
    ) {
        FieldLabel(stringResource(R.string.alarms_after_open_app))
        MusicAppPicker(
            selected = after.openApp,
            onSelected = { onAction(EditorAction.UpdateAfterDismiss(after.copy(openApp = it))) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.xs),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_after_routine),
            checked = after.showMorningRoutine,
            onCheckedChange = { onAction(EditorAction.UpdateAfterDismiss(after.copy(showMorningRoutine = it))) },
            summary = stringResource(R.string.alarms_after_routine_summary),
            icon = AppIcons.Checklist,
        )
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_after_briefing_card),
            checked = after.showBriefingCard,
            onCheckedChange = { onAction(EditorAction.UpdateAfterDismiss(after.copy(showBriefingCard = it))) },
            summary = stringResource(R.string.alarms_after_briefing_card_summary),
            icon = AppIcons.News,
        )
    }
}

/** Section 11: where the alarm rings (phone, watch or both) and whether the watch plays sound. */
@Composable
internal fun WatchSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val watch = editor.alarm.watch
    EditorSectionCard(
        section = EditorSection.WATCH,
        summary = sectionSummary(EditorSection.WATCH, state, now),
        expanded = editor.isExpanded(EditorSection.WATCH),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.WATCH)) },
        issues = state.issuesIn(EditorSection.WATCH),
        modifier = modifier,
    ) {
        WatchRingMode.entries.forEach { mode ->
            RadioRow(
                title = stringResource(mode.labelRes()),
                description = stringResource(mode.descriptionRes()),
                selected = watch.mode == mode,
                onClick = { onAction(EditorAction.UpdateWatch(watch.copy(mode = mode))) },
            )
        }
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_watch_sound),
            checked = watch.watchSound,
            onCheckedChange = { onAction(EditorAction.UpdateWatch(watch.copy(watchSound = it))) },
            summary = stringResource(R.string.alarms_watch_sound_summary),
            icon = AppIcons.VolumeUp,
            enabled = watch.mode != WatchRingMode.PHONE_ONLY,
        )
    }
}

/** Section 12: the ring screen's own theme and palette, weather and date. */
@Composable
internal fun AppearanceSection(
    state: EditorUiState.Ready,
    now: ZonedDateTime,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = state.editor
    val look = editor.alarm.appearance
    val appearance = LocalAppSettings.current.appearance
    val dark = AppTheme.isDark
    val tokens = AppTheme.tokens
    val ringTime = LocalTime.of(editor.alarm.time.hour, editor.alarm.time.minute)
    EditorSectionCard(
        section = EditorSection.APPEARANCE,
        summary = sectionSummary(EditorSection.APPEARANCE, state, now),
        expanded = editor.isExpanded(EditorSection.APPEARANCE),
        onToggle = { onAction(EditorAction.ToggleSection(EditorSection.APPEARANCE)) },
        issues = state.issuesIn(EditorSection.APPEARANCE),
        modifier = modifier,
    ) {
        FieldLabel(stringResource(R.string.alarms_look_theme))
        LazyRow(
            contentPadding = PaddingValues(horizontal = tokens.spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "app") {
                // "Follow the app": a preview of the app's own theme.
                val appTheme = appearance.ringThemeId ?: appearance.themeId
                val appPalette = if (appearance.ringThemeId != null) appearance.ringPaletteId else appearance.paletteIdFor(appTheme)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ThemePreviewCard(
                        themeId = appTheme,
                        paletteId = appPalette ?: ThemeCatalog.theme(appTheme).defaultPaletteId,
                        dark = dark,
                        selected = look.themeId == null,
                        onClick = { onAction(EditorAction.UpdateAppearance(look.copy(themeId = null, paletteId = null))) },
                        width = PREVIEW_WIDTH,
                        showName = false,
                        time = ringTime,
                    )
                    val label = stringResource(R.string.alarms_look_app_theme)
                    Text(
                        text = label,
                        style = tokens.typography.labelLarge.thaiSafe(label),
                        color = if (look.themeId == null) tokens.colors.primary else tokens.colors.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            items(ThemeCatalog.themes, key = { it.id.name }) { theme ->
                ThemePreviewCard(
                    themeId = theme.id,
                    paletteId = if (look.themeId == theme.id) look.paletteId ?: theme.defaultPaletteId else theme.defaultPaletteId,
                    dark = dark,
                    selected = look.themeId == theme.id,
                    onClick = { onAction(EditorAction.UpdateAppearance(look.copy(themeId = theme.id, paletteId = null))) },
                    width = PREVIEW_WIDTH,
                    time = ringTime,
                )
            }
        }
        val themeId = look.themeId
        if (themeId != null) {
            FieldLabel(stringResource(R.string.alarms_look_palette))
            PaletteSwatches(
                themeId = themeId,
                selectedPaletteId = look.paletteId ?: ThemeCatalog.theme(themeId).defaultPaletteId,
                dark = dark,
                onSelect = { onAction(EditorAction.UpdateAppearance(look.copy(paletteId = it))) },
                modifier = Modifier.padding(horizontal = tokens.spacing.lg),
            )
        }
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_look_weather),
            checked = look.showWeather,
            onCheckedChange = { onAction(EditorAction.UpdateAppearance(look.copy(showWeather = it))) },
            icon = AppIcons.Cloud,
        )
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_look_date),
            checked = look.showDate,
            onCheckedChange = { onAction(EditorAction.UpdateAppearance(look.copy(showDate = it))) },
            icon = AppIcons.Today,
        )
    }
}

/** SmartThings capability of dimmable lights (sunrise). */
private const val SUNRISE_CAPABILITY = "switchLevel"
private val PREVIEW_WIDTH = 104.dp
