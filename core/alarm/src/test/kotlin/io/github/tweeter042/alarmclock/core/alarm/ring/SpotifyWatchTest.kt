package io.github.tweeter042.alarmclock.core.alarm.ring

import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The experimental Spotify sound never leaves a silent alarm once Spotify stops (virtual time). */
class SpotifyWatchTest {

    private val grace = SpotifyWatch.GRACE_MILLIS

    @Test fun spotifyStoppingBringsTheToneBackAfterTheGrace() = runTest {
        val playing = MutableStateFlow(true)
        val stopped = async { SpotifyWatch.awaitStopped(playing, grace) }
        delay(60_000)
        assertFalse("playing: Spotify is the alarm sound", stopped.isCompleted)
        playing.value = false // connection lost, Spotify killed, the queue ended
        val at = currentTime
        assertTrue(stopped.await())
        assertEquals(at + grace, currentTime)
    }

    @Test fun aShortPauseOrATrackChangeKeepsSpotify() = runTest {
        val playing = MutableStateFlow(true)
        val stopped = async { SpotifyWatch.awaitStopped(playing, grace) }
        delay(1_000)
        playing.value = false
        delay(grace - 1_000)
        playing.value = true
        delay(10 * grace)
        assertFalse(stopped.isCompleted)
        stopped.cancel()
    }

    @Test fun aLauncherThatDoesNotWatchChangesNothingAndOneThatFailsCountsAsStopped() = runTest {
        assertFalse(SpotifyWatch.awaitStopped(SpotifyWatch.reports(launcher(emptyFlow())), grace))
        val failing = launcher(flow { emit(true); delay(1_000); error("session lost") })
        assertTrue(SpotifyWatch.awaitStopped(SpotifyWatch.reports(failing), grace))
        val throwing = object : MusicLauncher by launcher(emptyFlow()) {
            override fun spotifyPlaying(): Flow<Boolean> = error("not available")
        }
        assertTrue(SpotifyWatch.awaitStopped(SpotifyWatch.reports(throwing), grace))
    }

    private fun launcher(reports: Flow<Boolean>) = object : MusicLauncher {
        override fun installedTargets(): List<OpenAppTarget> = emptyList()
        override fun launch(context: Context, target: OpenAppTarget): Boolean = false
        override suspend fun startSpotifyPlayback(uri: String): Boolean = true
        override fun stopSpotifyPlayback() = Unit
        override fun spotifyPlaying(): Flow<Boolean> = reports
    }
}
