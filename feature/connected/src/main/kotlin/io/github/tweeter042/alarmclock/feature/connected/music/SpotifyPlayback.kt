package io.github.tweeter042.alarmclock.feature.connected.music

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.media.MediaBrowserService
import androidx.core.net.toUri
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.ceil

/**
 * When Spotify may be trusted to wake the user (pure): its audio goes to the media stream, which
 * Do Not Disturb or a muted media volume can silence while the alarm stream would still be heard.
 */
internal object SpotifyAudibility {
    /** The media volume is raised to at least this share of the maximum for the alarm. */
    const val MIN_VOLUME_FRACTION = 0.5

    /** Only with Do Not Disturb off (we cannot see whether DND lets media through). */
    fun allowed(interruptionFilter: Int, mediaMuted: Boolean): Boolean =
        !mediaMuted && (interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL || interruptionFilter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN)

    /** The media volume to use: the current one, or the minimum if lower. */
    fun targetVolume(current: Int, max: Int): Int {
        if (max <= 0) return current
        return maxOf(current, ceil(max * MIN_VOLUME_FRACTION).toInt()).coerceAtMost(max)
    }

    /**
     * True if a session in [state] (PlaybackState.STATE_…) with [playbackType]
     * (MediaController.PlaybackInfo.PLAYBACK_TYPE_…) plays on this phone. Playback on another device
     * (Spotify Connect: a remote session that only mirrors PLAYING) wakes nobody here.
     */
    fun playingHere(state: Int?, playbackType: Int?): Boolean =
        state == PlaybackState.STATE_PLAYING && playbackType != MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
}

/**
 * EXPERIMENTAL Spotify playback as an alarm sound: connects to Spotify's media browser service
 * (android.media.browse.MediaBrowser), asks it to play the URI and confirms through the media
 * session's PlaybackState (playing on this phone, not on a Spotify Connect device). Anything
 * unexpected (Spotify missing, not logged in, the service refusing this app, DND, no playback
 * within [CONFIRM_TIMEOUT_MILLIS]) returns false and the engine keeps its built-in tone.
 *
 * Confirmed playback is followed until [stop] ([playing]): the engine plays its tone again when
 * Spotify stops later (connection lost, Spotify killed, the queue ended, playback moved away).
 */
internal class SpotifyPlayback(private val context: Context) {

    private var browser: MediaBrowser? = null
    private var controller: MediaController? = null
    private var restoreVolume: Int? = null
    private var watch: Pair<MediaController, MediaController.Callback>? = null
    private val _playing = MutableStateFlow(false)

    /** True while the playback [start] confirmed plays on this phone (MusicLauncher.spotifyPlaying). */
    val playing: StateFlow<Boolean> get() = _playing

    /** True if Spotify exposes a media browser service this app can try. */
    fun serviceAvailable(): Boolean = findService() != null

    suspend fun start(uri: String): Boolean {
        val spotifyUri = MusicLinks.spotifyUri(uri) ?: return false.also { ConnLog.w(ConnLog.MUSIC, "Not a Spotify URI") }
        val component = findService() ?: return false.also { ConnLog.i(ConnLog.MUSIC, "Spotify media service not found") }
        return withContext(Dispatchers.Main) {
            stopInternal()
            val connected = withTimeoutOrNull(CONNECT_TIMEOUT_MILLIS) { connect(component) }
            if (connected == null) {
                ConnLog.i(ConnLog.MUSIC, "Spotify refused or did not answer the connection")
                stopInternal()
                return@withContext false
            }
            val session = runCatching { MediaController(context, connected.sessionToken) }.getOrNull()
                ?: return@withContext false.also { stopInternal() }
            controller = session
            if (!prepareAudio()) {
                ConnLog.i(ConnLog.MUSIC, "Do Not Disturb or muted media: keeping the alarm tone")
                stopInternal()
                return@withContext false
            }
            val playing = withTimeoutOrNull(CONFIRM_TIMEOUT_MILLIS) {
                runCatching { session.transportControls.playFromUri(spotifyUri.toUri(), Bundle()) }
                if (awaitPlaying(session, RETRY_AFTER_MILLIS)) return@withTimeoutOrNull true
                // Some Spotify versions only accept media ids.
                runCatching { session.transportControls.playFromMediaId(spotifyUri, Bundle()) }
                awaitPlaying(session, CONFIRM_TIMEOUT_MILLIS)
            } == true
            if (playing) {
                watchPlayback(session)
            } else {
                ConnLog.i(ConnLog.MUSIC, "Spotify playback not confirmed")
                stopInternal()
            }
            playing
        }
    }

    fun stop() {
        runCatching { stopInternal() }
    }

    private fun stopInternal() {
        watch?.let { (session, callback) -> runCatching { session.unregisterCallback(callback) } }
        watch = null
        _playing.value = false
        controller?.let { runCatching { it.transportControls.pause() } }
        controller = null
        browser?.let { runCatching { it.disconnect() } }
        browser = null
        restoreVolume?.let { volume ->
            runCatching { context.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0) }
        }
        restoreVolume = null
    }

    private fun findService(): ComponentName? = runCatching {
        context.packageManager
            .queryIntentServices(Intent(MediaBrowserService.SERVICE_INTERFACE).setPackage(MusicApps.SPOTIFY), 0)
            .firstOrNull()
            ?.serviceInfo
            ?.let { ComponentName(it.packageName, it.name) }
    }.getOrNull()

    private suspend fun connect(component: ComponentName): MediaBrowser? = suspendCancellableCoroutine { continuation ->
        var created: MediaBrowser? = null
        val callback = object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                continuation.resumeOnce(created)
            }

            override fun onConnectionFailed() {
                continuation.resumeOnce(null)
            }

            override fun onConnectionSuspended() {
                continuation.resumeOnce(null)
            }
        }
        val mediaBrowser = runCatching { MediaBrowser(context, component, callback, Bundle()) }.getOrNull()
        if (mediaBrowser == null) {
            continuation.resumeOnce(null)
            return@suspendCancellableCoroutine
        }
        created = mediaBrowser
        browser = mediaBrowser
        runCatching { mediaBrowser.connect() }.onFailure { continuation.resumeOnce(null) }
        continuation.invokeOnCancellation { runCatching { mediaBrowser.disconnect() } }
    }

    private fun <T> CancellableContinuation<T>.resumeOnce(value: T) {
        if (isActive) resume(value)
    }

    /** DND off and media audible; raises a low media volume (restored on stop). */
    private fun prepareAudio(): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        val notifications = context.getSystemService(NotificationManager::class.java)
        val filter = notifications?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        val muted = runCatching { audio.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
        if (!SpotifyAudibility.allowed(filter, muted)) return false
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val target = SpotifyAudibility.targetVolume(current, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        if (target > current) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }.onSuccess { restoreVolume = current }
        }
        return true
    }

    /** True if [session] plays on this phone right now. */
    private fun playsHere(session: MediaController, state: PlaybackState? = session.playbackState): Boolean =
        SpotifyAudibility.playingHere(state?.state, runCatching { session.playbackInfo?.playbackType }.getOrNull())

    /** Follows the confirmed playback of [session] until [stop]: [playing] mirrors it. */
    private fun watchPlayback(session: MediaController) {
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                _playing.value = playsHere(session, state)
            }

            override fun onAudioInfoChanged(info: MediaController.PlaybackInfo) {
                _playing.value = SpotifyAudibility.playingHere(session.playbackState?.state, info.playbackType)
            }

            override fun onSessionDestroyed() {
                _playing.value = false
            }
        }
        val registered = runCatching { session.registerCallback(callback, Handler(Looper.getMainLooper())) }.isSuccess
        if (registered) watch = session to callback
        // Not watchable: reported as stopped, so the engine's tone plays (never a silent alarm).
        _playing.value = registered && playsHere(session)
    }

    private suspend fun awaitPlaying(session: MediaController, timeoutMillis: Long): Boolean {
        if (playsHere(session)) {
            // Already playing something: give the new request a moment, then accept the state.
            delay(SETTLE_MILLIS)
            return playsHere(session)
        }
        val playing = CompletableDeferred<Boolean>()
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                if (playsHere(session, state)) playing.complete(true)
            }

            override fun onSessionDestroyed() {
                playing.complete(false)
            }
        }
        session.registerCallback(callback)
        return try {
            withTimeoutOrNull(timeoutMillis) { playing.await() } == true
        } finally {
            runCatching { session.unregisterCallback(callback) }
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 5_000L
        /** Confirmation window of the whole request (play + check). */
        const val CONFIRM_TIMEOUT_MILLIS = 10_000L
        const val RETRY_AFTER_MILLIS = 4_000L
        const val SETTLE_MILLIS = 1_500L
    }
}
