package io.github.tweeter042.alarmclock.feature.sleep.sounds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.model.settings.SleepSoundSettings
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SoundsUiState(
    val loaded: Boolean = false,
    /** The remembered choices (settings.sleepSounds). */
    val selection: SleepSoundSettings = SleepSoundSettings(),
    val playback: SoundPlaybackState = SoundPlaybackState(),
)

/**
 * Sleep sounds: every choice is remembered in settings.sleepSounds and applied live to a sound
 * that is playing. Tapping a sound plays it (or crossfades to it).
 */
class SleepSoundsViewModel(
    private val settings: SettingsRepository,
    private val player: SleepSoundPlayer,
) : ViewModel() {

    val state: StateFlow<SoundsUiState> = combine(
        settings.settings.map { it.sleepSounds }.catch { e -> if (e is CancellationException) throw e else emit(AppSettings().sleepSounds) },
        player.state,
    ) { selection, playback -> SoundsUiState(loaded = true, selection = selection, playback = playback) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoundsUiState())

    private val current: SleepSoundSettings get() = state.value.selection

    fun selectSound(sound: SleepSound) {
        save { it.copy(lastSound = sound) }
        val playback = player.state.value
        when {
            playback.isActive && playback.sound != sound -> player.setSound(sound)
            playback.status == SoundStatus.PAUSED -> player.resume()
            !playback.isActive -> player.play(PlayRequest.from(current.copy(lastSound = sound)))
        }
    }

    /** While dragging: the playing sound follows the slider. */
    fun previewVolume(percent: Int) {
        if (player.state.value.isActive) player.setVolume(percent.coerceIn(0, 100))
    }

    /** Slider released: remember the volume. */
    fun commitVolume(percent: Int) {
        val p = percent.coerceIn(0, 100)
        previewVolume(p)
        save { it.copy(volumePercent = p) }
    }

    fun setTimer(minutes: Int) {
        save { it.copy(timerMinutes = minutes.coerceAtLeast(0)) }
        if (player.state.value.isActive) player.setTimer(minutes)
    }

    fun setFadeOut(seconds: Int) {
        save { it.copy(fadeOutSeconds = seconds.coerceAtLeast(0)) }
        if (player.state.value.isActive) player.setFadeOut(seconds)
    }

    fun play() = player.play(PlayRequest.from(current))

    fun pause() = player.pause()

    fun resume() = player.resume()

    fun stop() = player.stop()

    override fun onCleared() {
        player.close()
    }

    private fun save(transform: (SleepSoundSettings) -> SleepSoundSettings) {
        viewModelScope.launch {
            try {
                settings.update { it.copy(sleepSounds = transform(it.sleepSounds)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SleepTrace.e("Sleep sound choice could not be saved", e)
            }
        }
    }
}
