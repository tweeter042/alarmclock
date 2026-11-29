package io.github.tweeter042.alarmclock.core.alarm.ring

import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest

/**
 * Watches Spotify once it confirmed playing the alarm (experimental Spotify sound): the alarm
 * must never go silent when Spotify stops later — connection lost after the first buffer, Spotify
 * killed by Device care, the queue ended, playback moved to another device.
 */
internal object SpotifyWatch {

    /**
     * How long Spotify may report "not playing" before the alarm tone plays again: track changes
     * and short buffering are no reason to switch.
     */
    const val GRACE_MILLIS = 5_000L

    /**
     * [MusicLauncher.spotifyPlaying] of [music], made safe: a launcher that fails to report counts
     * as "not playing" (the tone comes back), one that does not watch playback reports nothing.
     */
    fun reports(music: MusicLauncher): Flow<Boolean> =
        flow { emitAll(music.spotifyPlaying()) }.catch { emit(false) }

    /**
     * Suspends until [playing] has said "not playing" for [graceMillis] without "playing" again in
     * between, and returns true; returns false if [playing] ends before that (nothing watched).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun awaitStopped(playing: Flow<Boolean>, graceMillis: Long): Boolean =
        playing
            .distinctUntilChanged()
            .transformLatest { isPlaying ->
                if (!isPlaying) {
                    delay(graceMillis)
                    emit(Unit)
                }
            }
            .firstOrNull() != null
}
