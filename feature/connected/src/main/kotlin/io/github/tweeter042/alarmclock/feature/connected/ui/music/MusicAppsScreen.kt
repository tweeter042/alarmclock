package io.github.tweeter042.alarmclock.feature.connected.ui.music

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.music.MusicLinks
import io.github.tweeter042.alarmclock.feature.connected.ui.common.AppIconImage
import io.github.tweeter042.alarmclock.feature.connected.ui.common.BodyText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ButtonRow
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ConnectedScaffold
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Group
import io.github.tweeter042.alarmclock.feature.connected.ui.common.GroupDivider
import io.github.tweeter042.alarmclock.feature.connected.ui.common.HelpText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.InfoCard
import io.github.tweeter042.alarmclock.feature.connected.ui.common.StatusHeader
import io.github.tweeter042.alarmclock.feature.connected.ui.common.StatusTone
import io.github.tweeter042.alarmclock.feature.connected.ui.common.RowButtons
import io.github.tweeter042.alarmclock.feature.connected.ui.common.isLargeFont
import io.github.tweeter042.alarmclock.feature.connected.ui.common.toneColor

internal class MusicAppsActions(
    val onOpen: (OpenAppTarget) -> Unit = {},
    val onTestSpotify: (String) -> Unit = {},
    val onStopSpotify: () -> Unit = {},
)

internal object MusicTags {
    const val LIST = "conn_music_list"
}

/** A public Spotify playlist for the test ("Today's Top Hits"). */
internal const val SPOTIFY_SAMPLE_URI = "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"

@Composable
internal fun MusicAppsScreen(state: MusicAppsUiState, actions: MusicAppsActions, onBack: () -> Unit) {
    ConnectedScaffold(title = stringResource(R.string.conn_music_title), onBack = onBack, testTag = MusicTags.LIST) {
        item(key = "intro") {
            InfoCard(
                title = stringResource(R.string.conn_music_intro_title),
                body = stringResource(R.string.conn_music_intro_body),
                icon = AppIcons.Music,
            )
        }
        item(key = "apps") {
            Group(title = stringResource(R.string.conn_music_section_installed), footer = stringResource(R.string.conn_music_installed_footer)) {
                when {
                    !state.loaded -> LoadingState()
                    state.apps.isEmpty() -> BodyText(stringResource(R.string.conn_music_none))
                    else -> {
                        val large = isLargeFont()
                        state.apps.forEachIndexed { index, app ->
                            if (index > 0) GroupDivider()
                            val open: @Composable () -> Unit = {
                                AppButton(
                                    text = stringResource(R.string.conn_music_open),
                                    onClick = { actions.onOpen(app) },
                                    variant = AppButtonVariant.Text,
                                    size = AppButtonSize.Small,
                                )
                            }
                            AppListItem(headline = app.label, leading = { AppIconImage(app.packageName) }, trailing = if (large) null else open)
                            if (large) RowButtons { open() }
                        }
                    }
                }
            }
        }
        item(key = "youtube") {
            InfoCard(
                title = stringResource(R.string.conn_music_youtube_title),
                body = stringResource(R.string.conn_music_youtube_body),
                icon = AppIcons.Info,
                variant = AppCardVariant.Outlined,
            )
        }
        item(key = "spotify") { SpotifyGroup(state, actions) }
    }
}

@Composable
private fun SpotifyGroup(state: MusicAppsUiState, actions: MusicAppsActions) {
    var uri by rememberSaveable { mutableStateOf(SPOTIFY_SAMPLE_URI) }
    val valid = MusicLinks.spotifyUri(uri) != null
    val (pill, tone) = when {
        !state.spotifyInstalled -> stringResource(R.string.conn_music_spotify_missing) to StatusTone.NEUTRAL
        !state.spotifyServiceFound -> stringResource(R.string.conn_music_spotify_no_service) to StatusTone.WARNING
        else -> stringResource(R.string.conn_music_spotify_ready) to StatusTone.GOOD
    }
    Group(title = stringResource(R.string.conn_music_section_spotify), footer = stringResource(R.string.conn_music_spotify_footer)) {
        StatusHeader(
            title = stringResource(R.string.conn_music_spotify_title),
            pill = pill,
            tone = tone,
            details = listOf(stringResource(R.string.conn_music_spotify_body)),
            icon = AppIcons.Headphones,
        )
        if (state.spotifyInstalled) {
            GroupDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm)) {
                AppTextField(
                    value = uri,
                    onValueChange = { uri = it.trim() },
                    label = stringResource(R.string.conn_music_spotify_uri),
                    errorText = if (uri.isNotBlank() && !valid) stringResource(R.string.conn_music_link_invalid) else null,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                )
            }
            when (state.spotifyTest) {
                SpotifyTest.PLAYING -> HelpText(stringResource(R.string.conn_music_spotify_playing), color = toneColor(StatusTone.GOOD, 4.5f))
                SpotifyTest.FAILED -> HelpText(stringResource(R.string.conn_music_spotify_failed), color = toneColor(StatusTone.ERROR, 4.5f))
                else -> Unit
            }
            ButtonRow {
                if (state.spotifyTest == SpotifyTest.PLAYING) {
                    AppButton(text = stringResource(R.string.conn_music_spotify_stop), onClick = actions.onStopSpotify, leadingIcon = AppIcons.Stop)
                } else {
                    AppButton(
                        text = stringResource(if (state.spotifyTest == SpotifyTest.RUNNING) R.string.conn_music_spotify_testing else R.string.conn_music_spotify_test),
                        onClick = { actions.onTestSpotify(uri) },
                        enabled = valid && state.spotifyTest != SpotifyTest.RUNNING,
                        variant = AppButtonVariant.Tonal,
                        leadingIcon = AppIcons.Play,
                    )
                }
            }
        }
    }
}
