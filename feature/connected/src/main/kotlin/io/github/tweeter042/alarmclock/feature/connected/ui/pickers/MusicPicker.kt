package io.github.tweeter042.alarmclock.feature.connected.ui.pickers

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.music.LinkCheck
import io.github.tweeter042.alarmclock.feature.connected.music.LinkKind
import io.github.tweeter042.alarmclock.feature.connected.music.MusicApps
import io.github.tweeter042.alarmclock.feature.connected.music.MusicLinks
import io.github.tweeter042.alarmclock.feature.connected.ui.common.AppIconImage
import io.github.tweeter042.alarmclock.feature.connected.ui.common.BodyText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ButtonRow
import io.github.tweeter042.alarmclock.feature.connected.ui.common.GroupDivider
import io.github.tweeter042.alarmclock.feature.connected.ui.common.HelpText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The music app picker (behind the frozen [io.github.tweeter042.alarmclock.feature.connected.MusicAppPicker]). */
@Composable
internal fun MusicPickerImpl(
    selected: OpenAppTarget?,
    onSelected: (OpenAppTarget?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val music = LocalAppGraph.current.music
    var open by rememberSaveable { mutableStateOf(false) }
    val link = selected?.uri?.takeIf { it.isNotBlank() }
    PickerField(
        icon = AppIcons.Music,
        value = selected?.label ?: stringResource(R.string.conn_picker_no_app),
        hint = when {
            selected == null -> stringResource(R.string.conn_picker_app_hint)
            link == null -> stringResource(R.string.conn_picker_app_opens)
            else -> stringResource(opensLabel(MusicLinks.kindOf(link)))
        },
        leading = if (selected != null) {
            {
                AppIconImage(selected.packageName, Modifier.size(32.dp)) {
                    Icon(AppIcons.Music, contentDescription = null, tint = AppTheme.colors.primary)
                }
            }
        } else {
            null
        },
        onClick = { open = true },
        onClickLabel = stringResource(R.string.conn_picker_app_title),
        modifier = modifier,
    )
    if (open) {
        val apps by produceState<List<OpenAppTarget>?>(null, music) {
            value = withContext(Dispatchers.IO) { runCatching { music.installedTargets() }.getOrDefault(emptyList()) }
        }
        AppBottomSheet(onDismissRequest = { open = false }, title = stringResource(R.string.conn_picker_app_title)) {
            MusicPickerSheetContent(
                apps = apps,
                selected = selected,
                onDone = { target ->
                    open = false
                    if (target != selected) onSelected(target)
                },
            )
        }
    }
}

/** Installed music apps (radio), then an optional playlist link for the chosen app. */
@Composable
internal fun ColumnScope.MusicPickerSheetContent(
    apps: List<OpenAppTarget>?,
    selected: OpenAppTarget?,
    onDone: (OpenAppTarget?) -> Unit,
) {
    var packageName by rememberSaveable { mutableStateOf(selected?.packageName) }
    var link by rememberSaveable { mutableStateOf(selected?.uri.orEmpty()) }
    // A chosen app that is not installed any more (e.g. after restoring a backup) stays listed.
    val choices = apps?.let { list -> if (selected != null && list.none { it.packageName == selected.packageName }) list + selected else list }
    val check = packageName?.let { MusicLinks.check(it, link) } ?: LinkCheck.Empty
    Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
        AppListItem(
            headline = stringResource(R.string.conn_picker_no_app),
            leading = { AppRadioButton(selected = packageName == null, onClick = null) },
            modifier = Modifier.selectable(selected = packageName == null, role = Role.RadioButton, onClick = { packageName = null }),
        )
        GroupDivider()
        when {
            choices == null -> LoadingState()
            choices.isEmpty() -> BodyText(stringResource(R.string.conn_music_none))
            else -> choices.forEach { app ->
                val isSelected = app.packageName == packageName
                val installed = apps?.any { it.packageName == app.packageName } == true
                AppListItem(
                    headline = app.label,
                    supporting = if (installed) null else stringResource(R.string.conn_picker_app_not_installed),
                    leading = { AppIconImage(app.packageName) },
                    trailing = { AppRadioButton(selected = isSelected, onClick = null) },
                    modifier = Modifier.selectable(selected = isSelected, role = Role.RadioButton, onClick = { packageName = app.packageName }),
                )
            }
        }
    }
    val chosen = packageName
    if (chosen != null) {
        GroupDivider()
        Column(Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm)) {
            AppTextField(
                value = link,
                onValueChange = { text ->
                    link = text
                    // Pasting another app's link picks that app (if it is installed).
                    MusicLinks.appFor(text)?.takeIf { owner -> owner != chosen && apps?.any { it.packageName == owner } == true }?.let { packageName = it }
                },
                label = stringResource(R.string.conn_picker_link_label),
                placeholder = stringResource(linkExample(chosen)),
                errorText = if (check == LinkCheck.Invalid) stringResource(R.string.conn_music_link_invalid) else null,
                supportingText = stringResource(linkHint(chosen)),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            )
        }
        if (chosen == MusicApps.YOUTUBE_MUSIC) HelpText(stringResource(R.string.conn_picker_youtube_note))
    }
    ButtonRow {
        AppButton(
            text = stringResource(R.string.conn_done),
            enabled = check != LinkCheck.Invalid,
            leadingIcon = AppIcons.Check,
            onClick = {
                val app = chosen?.let { id -> choices?.firstOrNull { it.packageName == id } }
                onDone(app?.copy(uri = (check as? LinkCheck.Valid)?.uri))
            },
        )
    }
}

/** "Opens a playlist" for a link of that kind. */
internal fun opensLabel(kind: LinkKind): Int = when (kind) {
    LinkKind.PLAYLIST -> R.string.conn_picker_opens_playlist
    LinkKind.ALBUM -> R.string.conn_picker_opens_album
    LinkKind.TRACK -> R.string.conn_picker_opens_track
    LinkKind.ARTIST -> R.string.conn_picker_opens_artist
    LinkKind.OTHER -> R.string.conn_picker_opens_link
}

private fun linkExample(packageName: String): Int = when (packageName) {
    MusicApps.SPOTIFY -> R.string.conn_picker_link_example_spotify
    MusicApps.YOUTUBE_MUSIC -> R.string.conn_picker_link_example_youtube
    else -> R.string.conn_picker_link_example_other
}

private fun linkHint(packageName: String): Int = when (packageName) {
    MusicApps.SPOTIFY -> R.string.conn_picker_link_hint_spotify
    MusicApps.YOUTUBE_MUSIC -> R.string.conn_picker_link_hint_youtube
    else -> R.string.conn_picker_link_hint_other
}
