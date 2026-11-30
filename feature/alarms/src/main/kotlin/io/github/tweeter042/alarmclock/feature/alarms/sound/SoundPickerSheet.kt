package io.github.tweeter042.alarmclock.feature.alarms.sound

import android.app.Activity
import android.content.ActivityNotFoundException
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.alarm.ToneUris
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.SectionHeader
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import io.github.tweeter042.alarmclock.core.model.alarm.SoundConfig
import io.github.tweeter042.alarmclock.core.model.alarm.SoundSource
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.edit.HelpText
import io.github.tweeter042.alarmclock.feature.alarms.edit.IntSlider
import io.github.tweeter042.alarmclock.feature.alarms.list.rememberSheetCloser
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmRules
import io.github.tweeter042.alarmclock.feature.alarms.model.SpotifyLinks
import io.github.tweeter042.alarmclock.feature.alarms.model.SpotifyParseResult
import io.github.tweeter042.alarmclock.feature.alarms.ui.labelRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.messageRes
import io.github.tweeter042.alarmclock.feature.alarms.ui.thaiSafe
import io.github.tweeter042.alarmclock.feature.alarms.ui.toneName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.net.toUri

private enum class SoundPage { MAIN, PLAYLIST, SPOTIFY }

/**
 * Chooses what an alarm plays: a bundled tone (with preview), one of the phone's alarm sounds,
 * an audio file, a playlist of files, a Spotify link (experimental) or vibration only. Changes
 * apply to the draft at once; previews play on the alarm stream at the alarm's volume.
 */
@Composable
internal fun SoundPickerSheet(
    sound: SoundConfig,
    onSoundChange: (SoundConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val player = rememberTonePreviewPlayer()
    val close = rememberSheetCloser(sheetState) {
        player.stop()
        onDismiss()
    }
    var page by rememberSaveable { mutableStateOf(SoundPage.MAIN) }
    val motion = AppTheme.motion
    AppBottomSheet(
        onDismissRequest = {
            player.stop()
            onDismiss()
        },
        sheetState = sheetState,
    ) {
        // One constant (full) height for every page: a sheet whose content shrinks while it is
        // open keeps stale anchors, so the pages never change the sheet's size.
        AnimatedContent(
            targetState = page,
            transitionSpec = { (fadeIn(motion.fade(motion.mediumMillis)) togetherWith fadeOut(motion.fade())).using(null) },
            label = "soundPage",
            modifier = Modifier.fillMaxHeight(),
        ) { current ->
            when (current) {
                SoundPage.MAIN -> MainPage(
                    sound = sound,
                    player = player,
                    onSoundChange = onSoundChange,
                    onOpenPlaylist = {
                        player.stop()
                        page = SoundPage.PLAYLIST
                    },
                    onOpenSpotify = {
                        player.stop()
                        page = SoundPage.SPOTIFY
                    },
                    onDone = { close {} },
                )
                SoundPage.PLAYLIST -> PlaylistPage(
                    sound = sound,
                    player = player,
                    onUse = {
                        onSoundChange(it)
                        page = SoundPage.MAIN
                    },
                    onBack = {
                        player.stop()
                        page = SoundPage.MAIN
                    },
                )
                SoundPage.SPOTIFY -> SpotifyPage(
                    sound = sound,
                    onUse = {
                        onSoundChange(it)
                        page = SoundPage.MAIN
                    },
                    onBack = { page = SoundPage.MAIN },
                )
            }
        }
    }
}

@Composable
private fun PageHeader(title: String, onBack: (() -> Unit)?, trailing: (@Composable () -> Unit)? = null) {
    val tokens = AppTheme.tokens
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = if (onBack != null) tokens.spacing.sm else tokens.spacing.xl, end = tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) AppBackButton(onClick = onBack)
        Text(
            text = title,
            style = tokens.typography.titleLarge.thaiSafe(title),
            color = tokens.colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = if (onBack != null) tokens.spacing.xs else 0.dp),
        )
        trailing?.invoke()
    }
}

@Composable
private fun MainPage(
    sound: SoundConfig,
    player: TonePreviewPlayer,
    onSoundChange: (SoundConfig) -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenSpotify: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val access = rememberSoundAccess()
    val scope = rememberCoroutineScope()
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val current by rememberUpdatedState(sound)
    var error by remember { mutableStateOf<String?>(null) }
    val previewFailed = stringResource(R.string.alarms_picker_preview_failed)
    val fileFailed = stringResource(R.string.alarms_picker_file_failed)
    val overLimit = soundFilesLimitText(1)
    val noRingtoneApp = stringResource(R.string.alarms_picker_no_ringtone_app)
    val noFileApp = stringResource(R.string.alarms_picker_no_file_app)
    val pickerTitle = stringResource(R.string.alarms_picker_ringtones)
    player.onError = { error = previewFailed }

    fun preview(key: String, uri: Uri, toggle: Boolean) {
        error = null
        if (toggle) {
            player.toggle(key, uri, current.volumePercent, current.overrideSystemVolume)
        } else {
            player.play(key, uri, current.volumePercent, current.overrideSystemVolume)
        }
    }

    val ringtoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) SoundDocuments.pickedRingtone(result.data) else null
        if (uri != null) {
            scope.launch {
                val title = withContext(Dispatchers.IO) { SoundDocuments.ringtoneTitle(context, uri) }
                onSoundChange(current.copy(source = SoundSource.SystemRingtone(uri.toString(), title), vibrateOnly = false))
            }
        }
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val added = access.add(listOf(uri), current = emptyList(), max = 1)
                val item = added.items.firstOrNull()
                when {
                    item != null -> onSoundChange(current.copy(source = SoundSource.LocalFile(item.uri, item.title), vibrateOnly = false))
                    added.overLimit > 0 -> error = overLimit
                    else -> error = fileFailed
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        PageHeader(
            title = stringResource(R.string.alarms_picker_title),
            onBack = null,
            trailing = { AppButton(stringResource(R.string.alarms_picker_done), onClick = onDone, variant = AppButtonVariant.Text) },
        )
        if (!sound.vibrateOnly) {
            IntSlider(
                label = stringResource(R.string.alarms_sound_volume),
                value = sound.volumePercent,
                range = VOLUME_RANGE,
                step = VOLUME_STEP,
                onValueChange = { percent ->
                    onSoundChange(current.copy(volumePercent = percent))
                    player.updateVolume(percent, current.overrideSystemVolume)
                },
                valueLabel = { stringResource(R.string.alarms_percent, formatters.time.number(it)) },
            )
        }
        error?.let { message ->
            Row(Modifier.padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Error, contentDescription = null, tint = tokens.colors.error, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(tokens.spacing.sm))
                Text(message, style = tokens.typography.bodyMedium.thaiSafe(message), color = tokens.colors.error)
            }
        }
        AppListItem(
            headline = stringResource(R.string.alarms_picker_vibrate_only),
            supporting = stringResource(R.string.alarms_picker_vibrate_only_summary),
            leading = { AppRadioButton(selected = sound.vibrateOnly, onClick = null) },
            trailing = { Icon(AppIcons.Vibration, contentDescription = null, tint = tokens.colors.onSurfaceVariant) },
            onClick = {
                player.stop()
                onSoundChange(current.copy(vibrateOnly = true))
            },
        )

        SectionHeader(stringResource(R.string.alarms_picker_app_sounds))
        val loud = stringResource(R.string.alarms_picker_loud)
        BuiltInTones.ALL.forEach { tone ->
            val name = toneName(tone.id)
            val key = "tone:${tone.id}"
            val selected = !sound.vibrateOnly && (sound.source as? SoundSource.BuiltIn)?.toneId == tone.id
            val uri = remember(tone.id) { ToneUris.builtIn(context, tone.id) }
            AppListItem(
                headline = name,
                supporting = if (tone.loud) loud else null,
                leading = { AppRadioButton(selected = selected, onClick = null) },
                trailing = { PlayButton(name, playing = player.playingKey == key) { preview(key, uri, toggle = true) } },
                onClick = {
                    onSoundChange(current.copy(source = SoundSource.BuiltIn(tone.id), vibrateOnly = false))
                    preview(key, uri, toggle = false)
                },
                modifier = Modifier.semantics { this.selected = selected },
            )
        }

        SectionHeader(stringResource(R.string.alarms_picker_more))
        val source = sound.source
        val ringtone = source as? SoundSource.SystemRingtone
        SourceRow(
            title = stringResource(R.string.alarms_picker_ringtones),
            summary = ringtone?.title?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.alarms_picker_current, it) }
                ?: stringResource(R.string.alarms_picker_ringtones_summary),
            icon = AppIcons.Notifications,
            selected = !sound.vibrateOnly && ringtone != null,
            playKey = ringtone?.let { "uri:${it.uri}" },
            player = player,
            onPlay = { ringtone?.let { preview("uri:${it.uri}", it.uri.toUri(), toggle = true) } },
            onClick = {
                player.stop()
                try {
                    ringtoneLauncher.launch(SoundDocuments.ringtonePickerIntent(pickerTitle, ringtone?.uri))
                } catch (e: ActivityNotFoundException) {
                    Log.w("AlarmClock/Alarms", "No ringtone picker", e)
                    error = noRingtoneApp
                }
            },
        )
        val file = source as? SoundSource.LocalFile
        SourceRow(
            title = stringResource(R.string.alarms_picker_file),
            summary = file?.title?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.alarms_picker_current, it) }
                ?: stringResource(R.string.alarms_picker_file_summary),
            icon = AppIcons.Folder,
            selected = !sound.vibrateOnly && file != null,
            playKey = file?.let { "uri:${it.uri}" },
            player = player,
            onPlay = { file?.let { preview("uri:${it.uri}", it.uri.toUri(), toggle = true) } },
            onClick = {
                player.stop()
                try {
                    fileLauncher.launch(arrayOf(AUDIO_MIME))
                } catch (e: ActivityNotFoundException) {
                    Log.w("AlarmClock/Alarms", "No document picker", e)
                    error = noFileApp
                }
            },
        )
        val playlist = source as? SoundSource.Playlist
        SourceRow(
            title = stringResource(R.string.alarms_picker_playlist),
            summary = stringResource(R.string.alarms_picker_playlist_summary),
            icon = AppIcons.Playlist,
            selected = !sound.vibrateOnly && playlist != null,
            playKey = null,
            player = player,
            onPlay = {},
            onClick = onOpenPlaylist,
            chevron = true,
        )
        val spotify = source as? SoundSource.Spotify
        SourceRow(
            title = stringResource(R.string.alarms_picker_spotify),
            summary = spotify?.title?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.alarms_picker_current, it) }
                ?: stringResource(R.string.alarms_picker_spotify_summary),
            icon = AppIcons.Music,
            selected = !sound.vibrateOnly && spotify != null,
            playKey = null,
            player = player,
            onPlay = {},
            onClick = onOpenSpotify,
            chevron = true,
        )
        Spacer(Modifier.height(tokens.spacing.lg))
    }
}

@Composable
private fun PlayButton(name: String, playing: Boolean, onClick: () -> Unit) {
    AppIconButton(
        icon = if (playing) AppIcons.Stop else AppIcons.Play,
        contentDescription = stringResource(if (playing) R.string.alarms_picker_stop else R.string.alarms_picker_play, name),
        onClick = onClick,
        tint = if (playing) AppTheme.colors.primary else androidx.compose.ui.graphics.Color.Unspecified,
    )
}

@Composable
private fun SourceRow(
    title: String,
    summary: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    playKey: String?,
    player: TonePreviewPlayer,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    chevron: Boolean = false,
) {
    val play: @Composable () -> Unit = { PlayButton(title, playing = player.playingKey == playKey, onClick = onPlay) }
    val arrow: @Composable () -> Unit = { Icon(AppIcons.ChevronRight, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant) }
    AppListItem(
        headline = title,
        supporting = summary,
        leading = { if (selected) AppRadioButton(selected = true, onClick = null) else LeadingIcon(icon) },
        trailing = when {
            selected && playKey != null -> play
            chevron -> arrow
            else -> null
        },
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected },
    )
}

private val PlaylistSaver = listSaver<List<PlaylistItem>, String>(
    save = { items -> items.flatMap { listOf(it.uri, it.title) } },
    restore = { flat -> flat.chunked(2).map { PlaylistItem(it[0], it.getOrElse(1) { "" }) } },
)

@Composable
private fun PlaylistPage(
    sound: SoundConfig,
    player: TonePreviewPlayer,
    onUse: (SoundConfig) -> Unit,
    onBack: () -> Unit,
) {
    val access = rememberSoundAccess()
    val scope = rememberCoroutineScope()
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val initial = sound.source as? SoundSource.Playlist
    var items by rememberSaveable(stateSaver = PlaylistSaver) { mutableStateOf(initial?.items.orEmpty()) }
    var shuffle by rememberSaveable { mutableStateOf(initial?.shuffle ?: true) }
    var notice by remember { mutableStateOf<PlaylistNotice?>(null) }
    val noFileApp = stringResource(R.string.alarms_picker_no_file_app)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                // Only the files that fit get lasting access (the playlist's and the app's limits).
                val added = access.add(uris, current = items.map { it.uri }, max = SoundGrants.PLAYLIST_MAX)
                items = (items + added.items).distinctBy { it.uri }
                notice = PlaylistNotice.of(added)
            }
        }
    }
    val full = items.size >= SoundGrants.PLAYLIST_MAX
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        PageHeader(stringResource(R.string.alarms_playlist_title), onBack = onBack)
        notice?.let { HelpText(it.text(noFileApp)) }
        if (items.isEmpty()) {
            HelpText(stringResource(R.string.alarms_playlist_empty), Modifier.padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.md))
        }
        items.forEachIndexed { index, item ->
            val key = "uri:${item.uri}"
            AppListItem(
                headline = item.title.ifBlank { item.uri.substringAfterLast('/') },
                leading = { PlayButton(item.title, playing = player.playingKey == key) { player.toggle(key, item.uri.toUri(), sound.volumePercent, sound.overrideSystemVolume) } },
                trailing = {
                    Row {
                        AppIconButton(
                            icon = AppIcons.ExpandLess,
                            contentDescription = stringResource(R.string.alarms_playlist_up, item.title),
                            onClick = { items = items.move(index, index - 1) },
                            enabled = index > 0,
                        )
                        AppIconButton(
                            icon = AppIcons.ExpandMore,
                            contentDescription = stringResource(R.string.alarms_playlist_down, item.title),
                            onClick = { items = items.move(index, index + 1) },
                            enabled = index < items.lastIndex,
                        )
                        AppIconButton(
                            icon = AppIcons.Close,
                            contentDescription = stringResource(R.string.alarms_playlist_remove, item.title),
                            onClick = {
                                if (player.playingKey == key) player.stop()
                                items = items.filterIndexed { i, _ -> i != index }
                            },
                        )
                    }
                },
            )
        }
        if (full) {
            HelpText(
                formatters.time.localize(stringResource(R.string.alarms_playlist_full, SoundGrants.PLAYLIST_MAX)),
                Modifier.padding(horizontal = tokens.spacing.sm),
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.sm)) {
            AppButton(
                text = stringResource(R.string.alarms_playlist_add),
                onClick = {
                    try {
                        launcher.launch(arrayOf(AUDIO_MIME))
                    } catch (e: ActivityNotFoundException) {
                        Log.w("AlarmClock/Alarms", "No document picker", e)
                        notice = PlaylistNotice.NoFileApp
                    }
                },
                enabled = !full,
                variant = AppButtonVariant.Secondary,
                leadingIcon = AppIcons.Add,
            )
        }
        SettingsSwitchRow(
            title = stringResource(R.string.alarms_playlist_shuffle),
            checked = shuffle,
            onCheckedChange = { shuffle = it },
            summary = stringResource(R.string.alarms_playlist_shuffle_summary),
            icon = AppIcons.Repeat,
        )
        AppButton(
            text = stringResource(R.string.alarms_playlist_use),
            onClick = {
                player.stop()
                onUse(sound.copy(source = SoundSource.Playlist(items, shuffle), vibrateOnly = false))
            },
            enabled = items.isNotEmpty(),
            size = AppButtonSize.Large,
            modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.md),
        )
    }
}

/** Lasting access to the audio documents the picker adds (see [AlarmSoundAccess]). */
@Composable
private fun rememberSoundAccess(): AlarmSoundAccess {
    val context = LocalContext.current
    val graph = LocalAppGraph.current
    return remember(context, graph) { AlarmSoundAccess(context, graph) }
}

/** "1 file not added: your alarms can use up to 500 sound files in all. …" */
@Composable
private fun soundFilesLimitText(count: Int): String = rememberUiFormatters().time.localize(
    pluralStringResource(R.plurals.alarms_sound_files_limit, count, count, SoundGrants.MAX_HELD),
)

/** What the playlist page says after adding songs. */
private sealed interface PlaylistNotice {
    data object NoFileApp : PlaylistNotice
    data object Failed : PlaylistNotice
    data class OverPlaylist(val count: Int) : PlaylistNotice
    data class OverLimit(val count: Int) : PlaylistNotice

    @Composable
    fun text(noFileApp: String): String = when (this) {
        NoFileApp -> noFileApp
        Failed -> stringResource(R.string.alarms_picker_file_failed)
        is OverPlaylist -> rememberUiFormatters().time.localize(
            pluralStringResource(R.plurals.alarms_playlist_left_out, count, count, SoundGrants.PLAYLIST_MAX),
        )
        is OverLimit -> soundFilesLimitText(count)
    }

    companion object {
        /** The most useful thing to say about [added] (nothing when every file was added). */
        fun of(added: AddedSounds): PlaylistNotice? = when {
            added.overLimit > 0 -> OverLimit(added.overLimit)
            added.overPlaylist > 0 -> OverPlaylist(added.overPlaylist)
            added.failed > 0 -> Failed
            else -> null
        }
    }
}

@Composable
private fun SpotifyPage(sound: SoundConfig, onUse: (SoundConfig) -> Unit, onBack: () -> Unit) {
    val tokens = AppTheme.tokens
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val existing = sound.source as? SoundSource.Spotify
    var link by rememberSaveable { mutableStateOf(existing?.uri.orEmpty()) }
    var name by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    val result = remember(link) { SpotifyLinks.parse(link) }
    val success = result as? SpotifyParseResult.Success
    val typeLabel = success?.let { stringResource(it.type.labelRes()) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        PageHeader(stringResource(R.string.alarms_spotify_title), onBack = onBack)
        HelpText(stringResource(R.string.alarms_spotify_body), Modifier.padding(horizontal = tokens.spacing.sm))
        Column(Modifier.padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.sm), verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            AppTextField(
                value = link,
                onValueChange = { link = it.take(MAX_LINK_LENGTH) },
                label = stringResource(R.string.alarms_spotify_link),
                placeholder = stringResource(R.string.alarms_spotify_link_placeholder),
                leadingIcon = AppIcons.Link,
                supportingText = typeLabel?.let { stringResource(R.string.alarms_spotify_detected, it) },
                errorText = (result as? SpotifyParseResult.Failure)?.reason?.messageRes()?.let { stringResource(it) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                trailing = {
                    AppIconButton(
                        icon = AppIcons.Copy,
                        contentDescription = stringResource(R.string.alarms_spotify_paste),
                        onClick = {
                            scope.launch {
                                val text = runCatching { clipboard.getClipEntry()?.clipData?.getItemAt(0)?.text?.toString() }.getOrNull()
                                if (!text.isNullOrBlank()) link = text.take(MAX_LINK_LENGTH)
                            }
                        },
                    )
                },
            )
            AppTextField(
                value = name,
                onValueChange = { name = it.take(AlarmRules.LABEL_MAX_LENGTH) },
                label = stringResource(R.string.alarms_spotify_name),
                placeholder = typeLabel,
                leadingIcon = AppIcons.Label,
            )
            Row(verticalAlignment = Alignment.Top) {
                Icon(AppIcons.Info, contentDescription = null, tint = tokens.colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(tokens.spacing.sm))
                val fallback = stringResource(R.string.alarms_spotify_fallback)
                Text(fallback, style = tokens.typography.bodySmall.thaiSafe(fallback), color = tokens.colors.onSurfaceVariant)
            }
            AppButton(
                text = stringResource(R.string.alarms_spotify_use),
                onClick = {
                    val parsed = success ?: return@AppButton
                    onUse(sound.copy(source = SoundSource.Spotify(parsed.uri, name.trim().ifBlank { typeLabel.orEmpty() }), vibrateOnly = false))
                },
                enabled = success != null,
                size = AppButtonSize.Large,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun <T> List<T>.move(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    val list = toMutableList()
    list.add(to, list.removeAt(from))
    return list
}

private const val AUDIO_MIME = "audio/*"
private const val MAX_LINK_LENGTH = 300
private val VOLUME_RANGE = 5..100
private const val VOLUME_STEP = 5
