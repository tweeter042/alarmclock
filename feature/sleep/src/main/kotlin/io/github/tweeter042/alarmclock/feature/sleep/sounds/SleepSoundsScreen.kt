package io.github.tweeter042.alarmclock.feature.sleep.sounds

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFilterChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSlider
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.SleepTestTags
import io.github.tweeter042.alarmclock.feature.sleep.ui.Group
import io.github.tweeter042.alarmclock.feature.sleep.ui.HelpText
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepIcons
import io.github.tweeter042.alarmclock.feature.sleep.ui.SleepScaffold
import io.github.tweeter042.alarmclock.feature.sleep.ui.isLargeFont
import io.github.tweeter042.alarmclock.feature.sleep.ui.thaiSafe
import kotlin.math.roundToInt

internal class SoundsActions(
    val onBack: () -> Unit = {},
    val onSelect: (SleepSound) -> Unit = {},
    val onPreviewVolume: (Int) -> Unit = {},
    val onCommitVolume: (Int) -> Unit = {},
    val onTimer: (Int) -> Unit = {},
    val onFade: (Int) -> Unit = {},
    val onPlay: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onStop: () -> Unit = {},
)

/** Eight generated sounds as tiles, volume, sleep timer and fade-out, with the player in the lower half. */
@Composable
internal fun SleepSoundsScreen(state: SoundsUiState, actions: SoundsActions, modifier: Modifier = Modifier) {
    val f = rememberUiFormatters()
    val playback = state.playback
    // A playing sound shows its own (live) values; otherwise the remembered choices.
    val sound = if (playback.isActive) playback.sound else state.selection.lastSound
    val timer = if (playback.isActive) playback.timerMinutes else state.selection.timerMinutes
    val fade = if (playback.isActive) playback.fadeOutSeconds else state.selection.fadeOutSeconds
    val columns = if (isLargeFont()) 1 else 2
    SleepScaffold(
        title = stringResource(R.string.sleep_sounds_title),
        onBack = actions.onBack,
        modifier = modifier,
        testTag = SleepTestTags.SOUNDS,
        bottomBar = { PlayerBar(state, sound, f, actions) },
    ) {
        item(key = "sound_header") { SectionHeader(stringResource(R.string.sleep_sounds_section_sound)) }
        items(SoundCatalog.ORDER.chunked(columns), key = { row -> row.joinToString { it.name } }) { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.gutter)) {
                row.forEach { item ->
                    SoundTile(
                        sound = item,
                        selected = item == sound,
                        playing = playback.isPlaying && item == playback.sound,
                        onClick = { actions.onSelect(item) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
        item(key = "volume") { VolumeGroup(if (playback.isActive) playback.volumePercent else state.selection.volumePercent, f, actions) }
        item(key = "timer") {
            Group(title = stringResource(R.string.sleep_sounds_section_timer)) {
                val forever = stringResource(R.string.sleep_sounds_timer_forever)
                ChipRow {
                    SleepTimerMath.TIMER_OPTIONS.forEach { minutes ->
                        AppFilterChip(
                            text = timerLabel(minutes, f),
                            selected = SleepTimerMath.normalizeTimer(timer) == minutes,
                            onClick = { actions.onTimer(minutes) },
                            // TalkBack says "Until I stop it" rather than "infinity".
                            modifier = if (minutes == 0) Modifier.semantics { contentDescription = forever } else Modifier,
                        )
                    }
                }
                if (timer <= 0) HelpText(stringResource(R.string.sleep_sounds_until_stopped))
            }
        }
        item(key = "fade") {
            Group(title = stringResource(R.string.sleep_sounds_section_fade)) {
                ChipRow {
                    SleepTimerMath.FADE_OPTIONS.forEach { seconds ->
                        AppFilterChip(
                            text = fadeLabel(seconds, f),
                            selected = SleepTimerMath.normalizeFade(fade) == seconds,
                            onClick = { actions.onFade(seconds) },
                            enabled = timer > 0,
                        )
                    }
                }
                HelpText(stringResource(if (timer > 0) R.string.sleep_sounds_fade_hint else R.string.sleep_sounds_fade_hint_forever))
            }
        }
        item(key = "footer") { HelpText(stringResource(R.string.sleep_sounds_footer)) }
    }
}

@Composable
private fun SoundTile(sound: SleepSound, selected: Boolean, playing: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val tokens = AppTheme.tokens
    val name = stringResource(SoundCatalog.nameRes(sound))
    val description = stringResource(SoundCatalog.descriptionRes(sound))
    val stateText = when {
        playing -> stringResource(R.string.sleep_sounds_playing)
        selected -> stringResource(R.string.sleep_sounds_selected)
        else -> null
    }
    AppCard(
        onClick = onClick,
        modifier = modifier.semantics {
            this.selected = selected
            if (stateText != null) stateDescription = stateText
        },
        variant = if (selected) AppCardVariant.Emphasis else AppCardVariant.Default,
        onClickLabel = stringResource(R.string.sleep_sounds_play),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LeadingIcon(SleepIcons.sound(sound))
            Spacer(Modifier.weight(1f))
            when {
                playing -> Icon(AppIcons.VolumeUp, contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(20.dp))
                selected -> Icon(AppIcons.CheckCircle, contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(tokens.spacing.md))
        Text(name, style = tokens.typography.titleSmall.thaiSafe(name), color = LocalContentColor.current)
        Text(description, style = tokens.typography.bodySmall.thaiSafe(description), color = LocalContentColor.current.copy(alpha = 0.8f))
    }
}

@Composable
private fun VolumeGroup(volume: Int, f: UiFormatters, actions: SoundsActions) {
    // Local while dragging, so the thumb never jumps back while the setting is being saved.
    var dragging by remember { mutableFloatStateOf(-1f) }
    val value = if (dragging >= 0f) dragging else volume.toFloat()
    val resources = LocalResources.current
    // The slider's own label names the group (no section header repeating "Volume").
    Group(title = null) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm)) {
            Icon(AppIcons.VolumeOff, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            AppSlider(
                value = value,
                onValueChange = {
                    dragging = it
                    actions.onPreviewVolume(it.roundToInt())
                },
                onValueChangeFinished = {
                    if (dragging >= 0f) actions.onCommitVolume(dragging.roundToInt())
                    dragging = -1f
                },
                valueRange = 0f..100f,
                label = stringResource(R.string.sleep_sounds_section_volume),
                valueLabel = { resources.getString(R.string.sleep_sounds_volume_value, f.time.number(it.roundToInt())) },
                modifier = Modifier.weight(1f).padding(horizontal = AppTheme.spacing.sm),
            )
            Icon(AppIcons.VolumeUp, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
    ) { content() }
}

@Composable
private fun timerLabel(minutes: Int, f: UiFormatters): String =
    if (minutes <= 0) stringResource(R.string.sleep_sounds_timer_forever_short) else f.duration.duration(minutes * 60_000L)

@Composable
private fun fadeLabel(seconds: Int, f: UiFormatters): String =
    if (seconds <= 0) stringResource(R.string.sleep_sounds_fade_off) else f.duration.durationWithSeconds(seconds * 1_000L)

/** The player in the lower half: what is playing and when it stops, with play / pause / stop. */
@Composable
private fun PlayerBar(state: SoundsUiState, sound: SleepSound, f: UiFormatters, actions: SoundsActions) {
    val tokens = AppTheme.tokens
    val playback = state.playback
    val zone = rememberZone()
    val name = stringResource(SoundCatalog.nameRes(sound))
    val status = when {
        playback.status == SoundStatus.PAUSED -> stringResource(R.string.sleep_sounds_paused)
        playback.fadingOut -> stringResource(R.string.sleep_sounds_fading)
        playback.isPlaying && playback.endsAt != null -> stringResource(R.string.sleep_sounds_status_stops, f.time.time(playback.endsAt, zone))
        playback.isPlaying -> stringResource(R.string.sleep_sounds_until_stopped)
        else -> stringResource(R.string.sleep_sounds_status_ready, name)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .background(tokens.colors.bar)
            .navigationBarsPadding()
            .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.md),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            Text(status, style = tokens.typography.bodyMedium.thaiSafe(status), color = tokens.colors.onBackground, modifier = Modifier.fillMaxWidth())
            when (playback.status) {
                SoundStatus.IDLE -> AppButton(
                    text = stringResource(R.string.sleep_sounds_play),
                    onClick = actions.onPlay,
                    size = AppButtonSize.Large,
                    leadingIcon = AppIcons.Play,
                    modifier = Modifier.fillMaxWidth(),
                )
                SoundStatus.PLAYING, SoundStatus.PAUSED -> {
                    val playing = playback.status == SoundStatus.PLAYING
                    val buttons: @Composable (Modifier) -> Unit = { m ->
                        AppButton(
                            text = stringResource(if (playing) R.string.sleep_sounds_pause else R.string.sleep_sounds_resume),
                            onClick = if (playing) actions.onPause else actions.onResume,
                            variant = AppButtonVariant.Tonal,
                            size = AppButtonSize.Large,
                            leadingIcon = if (playing) AppIcons.Pause else AppIcons.Play,
                            modifier = m,
                        )
                    }
                    if (isLargeFont()) {
                        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
                            buttons(Modifier.fillMaxWidth())
                            StopButton(actions, Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
                            buttons(Modifier.weight(1f))
                            StopButton(actions, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopButton(actions: SoundsActions, modifier: Modifier) {
    AppButton(
        text = stringResource(R.string.sleep_sounds_stop),
        onClick = actions.onStop,
        size = AppButtonSize.Large,
        leadingIcon = AppIcons.Stop,
        modifier = modifier,
    )
}
