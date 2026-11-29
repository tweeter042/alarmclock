package io.github.tweeter042.alarmclock.feature.connected.ui.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.feature.connected.internal.catching
import io.github.tweeter042.alarmclock.feature.connected.music.MusicApps
import io.github.tweeter042.alarmclock.feature.connected.music.MusicSetup
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The experimental Spotify test on the Music apps screen. */
internal enum class SpotifyTest { IDLE, RUNNING, PLAYING, FAILED }

internal data class MusicAppsUiState(
    val loaded: Boolean = false,
    val apps: List<OpenAppTarget> = emptyList(),
    val spotifyInstalled: Boolean = false,
    /** Spotify exposes the media service the alarm playback tries. */
    val spotifyServiceFound: Boolean = false,
    val youTubeMusicInstalled: Boolean = false,
    val spotifyTest: SpotifyTest = SpotifyTest.IDLE,
)

/** Settings › Integrations › Music apps. */
internal class MusicAppsViewModel(
    private val launcher: MusicLauncher,
    private val setup: MusicSetup?,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val mutableState = MutableStateFlow(MusicAppsUiState())
    val state: StateFlow<MusicAppsUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val apps = withContext(io) { catching { launcher.installedTargets() }.getOrDefault(emptyList()) }
            val installed = apps.map { it.packageName }.toSet()
            val spotify = MusicApps.SPOTIFY in installed || setup?.isInstalled(MusicApps.SPOTIFY) == true
            val service = spotify && withContext(io) { catching { setup?.spotifyPlaybackPossible() == true }.getOrDefault(false) }
            mutableState.update {
                it.copy(
                    loaded = true,
                    apps = apps,
                    spotifyInstalled = spotify,
                    spotifyServiceFound = service,
                    youTubeMusicInstalled = MusicApps.YOUTUBE_MUSIC in installed,
                )
            }
        }
    }

    fun testSpotify(uri: String) {
        if (mutableState.value.spotifyTest == SpotifyTest.RUNNING) return
        mutableState.update { it.copy(spotifyTest = SpotifyTest.RUNNING) }
        viewModelScope.launch {
            val playing = catching { launcher.startSpotifyPlayback(uri) }.getOrDefault(false)
            mutableState.update { it.copy(spotifyTest = if (playing) SpotifyTest.PLAYING else SpotifyTest.FAILED) }
        }
    }

    fun stopSpotify() {
        runCatching { launcher.stopSpotifyPlayback() }
        mutableState.update { it.copy(spotifyTest = SpotifyTest.IDLE) }
    }

    override fun onCleared() {
        if (mutableState.value.spotifyTest == SpotifyTest.PLAYING) runCatching { launcher.stopSpotifyPlayback() }
    }
}
