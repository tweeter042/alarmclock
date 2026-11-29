package io.github.tweeter042.alarmclock.feature.settings.defaults

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsValueRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones
import io.github.tweeter042.alarmclock.core.model.alarm.ButtonAction
import io.github.tweeter042.alarmclock.core.model.alarm.SnoozeMode
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.model.alarm.VibrationPattern
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.Choice
import io.github.tweeter042.alarmclock.feature.settings.ui.ChoiceSheet
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.settings.ui.IntSlider
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.descriptionRes
import io.github.tweeter042.alarmclock.feature.settings.ui.labelRes
import io.github.tweeter042.alarmclock.feature.settings.ui.soundName
import io.github.tweeter042.alarmclock.feature.settings.ui.toneName

internal data class AlarmDefaultsActions(
    val onBack: () -> Unit = {},
    val onChange: ((Alarm) -> Alarm) -> Unit = {},
    val onTest: () -> Unit = {},
    /** Sound / vibration previews (null in screenshots). */
    val tonePreview: TonePreview? = null,
    val vibrationPreview: VibrationPreview? = null,
)

private enum class DefaultsSheet { TONE, FADE, PATTERN, SNOOZE_DURATION, SNOOZE_MAX, SNOOZE_MODE, RING_DURATION, AUTO_ACTION, VOLUME_BUTTONS, MEDIA_BUTTONS, WATCH }

internal fun minutes(f: UiFormatters, value: Int): String = f.duration.duration(value * 60_000L)

@Composable
internal fun fadeLabel(f: UiFormatters, seconds: Int): String =
    if (seconds <= 0) stringResource(R.string.settings_off) else f.duration.durationWithSeconds(seconds * 1_000L)

/** Settings › Alarm defaults: how new alarms sound, snooze and stop. */
@Composable
internal fun AlarmDefaultsScreen(alarm: Alarm, actions: AlarmDefaultsActions, snackbarHostState: SnackbarHostState? = null) {
    var sheet by rememberSaveable { mutableStateOf<DefaultsSheet?>(null) }
    val f = rememberUiFormatters()
    val resources = LocalResources.current
    val change = actions.onChange
    SettingsScaffold(
        title = stringResource(R.string.settings_defaults_title),
        onBack = actions.onBack,
        snackbarHostState = snackbarHostState,
        testTag = SettingsTestTags.ALARM_DEFAULTS,
    ) {
        item(key = "intro") {
            InfoCard(title = stringResource(R.string.settings_defaults_intro_title), body = stringResource(R.string.settings_defaults_intro_body), icon = AppIcons.AlarmAdd)
        }
        item(key = "sound") {
            SettingsGroup(title = stringResource(R.string.settings_defaults_sound)) {
                SettingsValueRow(title = stringResource(R.string.settings_defaults_tone), value = soundName(alarm.sound), onClick = { sheet = DefaultsSheet.TONE }, icon = AppIcons.Music)
                GroupDivider()
                IntSlider(
                    label = stringResource(R.string.settings_defaults_volume),
                    value = alarm.sound.volumePercent,
                    range = DefaultsOptions.MIN_VOLUME..100,
                    step = DefaultsOptions.VOLUME_STEP,
                    onValueChange = { v ->
                        change { it.copy(sound = it.sound.copy(volumePercent = v)) }
                        actions.tonePreview?.updateVolume(v)
                    },
                    valueLabel = { v -> resources.getString(R.string.settings_percent, f.time.number(v)) },
                )
                GroupDivider()
                SettingsValueRow(title = stringResource(R.string.settings_defaults_fade), value = fadeLabel(f, alarm.sound.fadeInSeconds), onClick = { sheet = DefaultsSheet.FADE }, icon = AppIcons.VolumeUp)
            }
        }
        item(key = "vibration") {
            SettingsGroup(title = stringResource(R.string.settings_defaults_vibration)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_defaults_vibrate),
                    checked = alarm.vibration.enabled,
                    onCheckedChange = { on -> change { it.copy(vibration = it.vibration.copy(enabled = on)) } },
                    icon = AppIcons.Vibration,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_pattern),
                    value = stringResource(alarm.vibration.pattern.labelRes()),
                    onClick = { sheet = DefaultsSheet.PATTERN },
                    enabled = alarm.vibration.enabled,
                )
            }
        }
        item(key = "snooze") {
            SettingsGroup(title = stringResource(R.string.settings_defaults_snooze)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_defaults_snooze_allow),
                    checked = alarm.snooze.enabled,
                    onCheckedChange = { on -> change { it.copy(snooze = it.snooze.copy(enabled = on)) } },
                    icon = AppIcons.Snooze,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_snooze_duration),
                    value = minutes(f, alarm.snooze.durationMinutes),
                    onClick = { sheet = DefaultsSheet.SNOOZE_DURATION },
                    enabled = alarm.snooze.enabled,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_snooze_max),
                    value = snoozeMaxLabel(f, alarm.snooze.maxCount),
                    onClick = { sheet = DefaultsSheet.SNOOZE_MAX },
                    enabled = alarm.snooze.enabled,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_snooze_mode),
                    value = stringResource(alarm.snooze.mode.labelRes()),
                    onClick = { sheet = DefaultsSheet.SNOOZE_MODE },
                    enabled = alarm.snooze.enabled,
                )
            }
        }
        item(key = "ringing") {
            SettingsGroup(title = stringResource(R.string.settings_defaults_ringing)) {
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_ring_duration),
                    value = minutes(f, alarm.dismiss.ringDurationMinutes),
                    onClick = { sheet = DefaultsSheet.RING_DURATION },
                    icon = AppIcons.Timelapse,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_auto_action),
                    value = stringResource(alarm.dismiss.autoAction.labelRes()),
                    onClick = { sheet = DefaultsSheet.AUTO_ACTION },
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_volume_buttons),
                    value = stringResource(alarm.dismiss.volumeButtons.labelRes()),
                    onClick = { sheet = DefaultsSheet.VOLUME_BUTTONS },
                    icon = AppIcons.VolumeUp,
                )
                GroupDivider()
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_media_buttons),
                    value = stringResource(alarm.dismiss.mediaButton.labelRes()),
                    onClick = { sheet = DefaultsSheet.MEDIA_BUTTONS },
                    icon = AppIcons.Headphones,
                )
                GroupDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_defaults_flip),
                    summary = stringResource(R.string.settings_defaults_flip_summary),
                    checked = alarm.dismiss.flipToSnooze,
                    onCheckedChange = { on -> change { it.copy(dismiss = it.dismiss.copy(flipToSnooze = on)) } },
                    icon = AppIcons.Phone,
                )
            }
        }
        item(key = "watch") {
            SettingsGroup(title = stringResource(R.string.settings_defaults_watch)) {
                SettingsValueRow(
                    title = stringResource(R.string.settings_defaults_watch_mode),
                    value = stringResource(alarm.watch.mode.labelRes()),
                    onClick = { sheet = DefaultsSheet.WATCH },
                    icon = AppIcons.Watch,
                )
            }
        }
        item(key = "test") {
            Row(Modifier.fillMaxWidth().padding(top = AppTheme.spacing.sm), horizontalArrangement = Arrangement.Center) {
                AppButton(text = stringResource(R.string.settings_defaults_test), onClick = actions.onTest, variant = AppButtonVariant.Tonal, leadingIcon = AppIcons.Play)
            }
        }
    }
    DefaultsSheets(sheet, alarm, actions, f, onDismiss = { sheet = null })
}

@Composable
private fun snoozeMaxLabel(f: UiFormatters, count: Int): String =
    if (count <= 0) stringResource(R.string.settings_defaults_snooze_unlimited) else pluralStringResource(R.plurals.settings_defaults_snooze_times, count, f.time.number(count))

@Composable
private fun DefaultsSheets(sheet: DefaultsSheet?, alarm: Alarm, actions: AlarmDefaultsActions, f: UiFormatters, onDismiss: () -> Unit) {
    val change = actions.onChange
    when (sheet) {
        DefaultsSheet.TONE -> {
            val selected = (alarm.sound.source as? SoundSource.BuiltIn)?.toneId
            val tones = BuiltInTones.ALL.map { Choice(it.id, toneName(it.id), if (it.loud) stringResource(R.string.settings_defaults_tone_loud) else null) }
            val preview = actions.tonePreview
            ChoiceSheet(
                title = stringResource(R.string.settings_defaults_tone),
                choices = tones,
                selected = selected,
                onSelect = { id ->
                    change { it.copy(sound = it.sound.copy(source = SoundSource.BuiltIn(id), vibrateOnly = false)) }
                    preview?.play(id, alarm.sound.volumePercent)
                },
                onDismiss = {
                    preview?.stop()
                    onDismiss()
                },
                closeOnSelect = false,
                footer = stringResource(R.string.settings_defaults_tone_footer),
                trailing = if (preview == null) null else { choice ->
                    val playing = preview.playing == choice.value
                    AppIconButton(
                        icon = if (playing) AppIcons.Stop else AppIcons.Play,
                        contentDescription = stringResource(if (playing) R.string.settings_preview_stop else R.string.settings_preview_play, choice.label),
                        onClick = { preview.toggle(choice.value, alarm.sound.volumePercent) },
                    )
                },
            )
        }
        DefaultsSheet.FADE -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_fade),
            choices = DefaultsOptions.FADE_SECONDS.map { Choice(it, fadeLabel(f, it)) },
            selected = DefaultsOptions.nearest(DefaultsOptions.FADE_SECONDS, alarm.sound.fadeInSeconds),
            onSelect = { s -> change { it.copy(sound = it.sound.copy(fadeInSeconds = s)) } },
            onDismiss = onDismiss,
        )
        DefaultsSheet.PATTERN -> {
            val preview = actions.vibrationPreview
            ChoiceSheet(
                title = stringResource(R.string.settings_defaults_pattern),
                choices = VibrationPattern.entries.map { Choice(it, stringResource(it.labelRes())) },
                selected = alarm.vibration.pattern,
                onSelect = { p ->
                    change { it.copy(vibration = it.vibration.copy(pattern = p, enabled = true)) }
                    if (preview?.available == true && preview.playing != p) preview.toggle(p)
                },
                onDismiss = {
                    preview?.stop()
                    onDismiss()
                },
                closeOnSelect = false,
                trailing = if (preview == null || !preview.available) null else { choice ->
                    val playing = preview.playing == choice.value
                    AppIconButton(
                        icon = if (playing) AppIcons.Stop else AppIcons.Vibration,
                        contentDescription = stringResource(if (playing) R.string.settings_preview_stop else R.string.settings_preview_play, choice.label),
                        onClick = { preview.toggle(choice.value) },
                    )
                },
            )
        }
        DefaultsSheet.SNOOZE_DURATION -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_snooze_duration),
            choices = DefaultsOptions.SNOOZE_MINUTES.map { Choice(it, minutes(f, it)) },
            selected = DefaultsOptions.nearest(DefaultsOptions.SNOOZE_MINUTES, alarm.snooze.durationMinutes),
            onSelect = { m -> change { it.copy(snooze = it.snooze.copy(durationMinutes = m)) } },
            onDismiss = onDismiss,
        )
        DefaultsSheet.SNOOZE_MAX -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_snooze_max),
            choices = DefaultsOptions.SNOOZE_MAX.map { Choice(it, snoozeMaxLabel(f, it)) },
            selected = DefaultsOptions.nearest(DefaultsOptions.SNOOZE_MAX, alarm.snooze.maxCount),
            onSelect = { n -> change { it.copy(snooze = it.snooze.copy(maxCount = n)) } },
            onDismiss = onDismiss,
        )
        DefaultsSheet.SNOOZE_MODE -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_snooze_mode),
            choices = SnoozeMode.entries.map { Choice(it, stringResource(it.labelRes()), stringResource(it.descriptionRes())) },
            selected = alarm.snooze.mode,
            onSelect = { mode -> change { it.copy(snooze = it.snooze.copy(mode = mode)) } },
            onDismiss = onDismiss,
        )
        DefaultsSheet.RING_DURATION -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_ring_duration),
            choices = DefaultsOptions.RING_MINUTES.map { Choice(it, minutes(f, it)) },
            selected = DefaultsOptions.nearest(DefaultsOptions.RING_MINUTES, alarm.dismiss.ringDurationMinutes),
            onSelect = { m -> change { it.copy(dismiss = it.dismiss.copy(ringDurationMinutes = m)) } },
            onDismiss = onDismiss,
        )
        DefaultsSheet.AUTO_ACTION -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_auto_action),
            choices = AutoAction.entries.map { Choice(it, stringResource(it.labelRes())) },
            selected = alarm.dismiss.autoAction,
            onSelect = { a -> change { it.copy(dismiss = it.dismiss.copy(autoAction = a)) } },
            onDismiss = onDismiss,
        )
        DefaultsSheet.VOLUME_BUTTONS -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_volume_buttons),
            choices = ButtonAction.entries.map { Choice(it, stringResource(it.labelRes())) },
            selected = alarm.dismiss.volumeButtons,
            onSelect = { a -> change { it.copy(dismiss = it.dismiss.copy(volumeButtons = a)) } },
            onDismiss = onDismiss,
            footer = stringResource(R.string.settings_defaults_buttons_footer),
        )
        DefaultsSheet.MEDIA_BUTTONS -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_media_buttons),
            choices = ButtonAction.entries.map { Choice(it, stringResource(it.labelRes())) },
            selected = alarm.dismiss.mediaButton,
            onSelect = { a -> change { it.copy(dismiss = it.dismiss.copy(mediaButton = a)) } },
            onDismiss = onDismiss,
            footer = stringResource(R.string.settings_defaults_media_footer),
        )
        DefaultsSheet.WATCH -> ChoiceSheet(
            title = stringResource(R.string.settings_defaults_watch_mode),
            choices = WatchRingMode.entries.map { Choice(it, stringResource(it.labelRes()), stringResource(it.descriptionRes())) },
            selected = alarm.watch.mode,
            onSelect = { m -> change { it.copy(watch = it.watch.copy(mode = m)) } },
            onDismiss = onDismiss,
        )
        null -> Unit
    }
}
