package io.github.tweeter042.alarmclock.feature.sleep.sounds

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.model.settings.SleepSoundSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.SleepChannels
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/**
 * Plays a sleep sound in the foreground (type mediaPlayback) with a MediaSession (lock screen /
 * One UI media controls, headset buttons) and a notification with pause, "+15 min" and stop.
 *
 * - Audio focus: an alarm ringing (or a call) takes focus, which stops the sound; a short
 *   notification sound only ducks it. Unplugging headphones pauses.
 * - Sleep timer: the sound fades out over the chosen time and is silent exactly at the end.
 * - The UI binds to [LocalBinder] for the live [SoundPlaybackState]; notifications and the
 *   bedtime reminder use the intent actions.
 */
class SleepSoundService : Service() {

    /** Controls handed to bound clients (same process). */
    interface Controls {
        val state: StateFlow<SoundPlaybackState>
        fun setSound(sound: SleepSound)
        fun setVolume(percent: Int)
        fun setTimer(minutes: Int)
        fun setFadeOut(seconds: Int)
        fun pause()
        fun resume()
        fun extend()
        fun stop()
    }

    inner class LocalBinder : Binder() {
        val controls: Controls get() = this@SleepSoundService.controls
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val state = MutableStateFlow(SoundPlaybackState())
    private val binder = LocalBinder()
    private val engine = SleepSoundEngine()
    private var session: MediaSession? = null
    private var focusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var timerJob: Job? = null

    /**
     * End of the sleep timer on the monotonic clock (SystemClock.elapsedRealtime). The timer runs
     * on this clock only, so changing the wall clock never stretches or cuts it; the wall-clock
     * [SoundPlaybackState.endsAt] is just for display.
     */
    private var deadline: Long? = null
    private var pauseJob: Job? = null
    private var stopJob: Job? = null
    private var noisyRegistered = false
    private var foreground = false

    /** Region settings for formatting (12/24 h, numerals), refreshed whenever a sound starts. */
    private var regionSnapshot = RegionSettings()

    private val audioManager: AudioManager? by lazy { getSystemService(AudioManager::class.java) }

    private val controls = object : Controls {
        override val state: StateFlow<SoundPlaybackState> get() = this@SleepSoundService.state.asStateFlow()
        override fun setSound(sound: SleepSound) = changeSound(sound)
        override fun setVolume(percent: Int) = changeVolume(percent)
        override fun setTimer(minutes: Int) = changeTimer(minutes)
        override fun setFadeOut(seconds: Int) = changeFade(seconds)
        override fun pause() = pausePlayback()
        override fun resume() = resumePlayback()
        override fun extend() = extendTimer()
        override fun stop() = stopPlayback()
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pausePlayback()
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        scope.launch {
            when (change) {
                // An alarm, a call or another player: sleep sounds end (they never resume on their own).
                AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    SleepTrace.i("Sleep sounds lost audio focus; stopping")
                    stopPlayback(fadeMillis = QUICK_FADE_MILLIS)
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> engine.setDucked(true)
                AudioManager.AUDIOFOCUS_GAIN -> engine.setDucked(false)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> if (enterForeground()) {
                val request = requestFrom(intent)
                if (request != null) play(request) else scope.launch { play(lastRequest()) }
            }
            ACTION_PLAY_LAST -> if (enterForeground()) scope.launch { play(lastRequest()) }
            ACTION_PAUSE -> pausePlayback()
            ACTION_RESUME -> when {
                state.value.status == SoundStatus.PAUSED -> resumePlayback()
                !state.value.isActive && enterForeground() -> scope.launch { play(lastRequest()) }
            }
            ACTION_EXTEND -> extendTimer()
            ACTION_STOP -> stopPlayback()
            else -> if (!state.value.isActive) stopSelfSafely()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        timerJob?.cancel()
        pauseJob?.cancel()
        engine.stop()
        releaseSystemResources()
        session?.release()
        session = null
        scope.cancel()
        super.onDestroy()
    }

    // ---------------------------------------------------------------------------------------
    // Playback
    // ---------------------------------------------------------------------------------------

    private fun play(request: PlayRequest) {
        stopJob?.cancel()
        pauseJob?.cancel()
        if (!requestFocus()) {
            SleepTrace.w("Audio focus denied; sleep sounds not started")
            finish()
            return
        }
        if (!engine.start(request.sound, request.volumePercent, SleepTimerMath.FADE_IN_MILLIS)) {
            finish()
            return
        }
        deadline = SleepTimerMath.endAt(monotonicNow(), request.timerMinutes)
        state.value = SoundPlaybackState(
            status = SoundStatus.PLAYING,
            sound = request.sound,
            volumePercent = request.volumePercent.coerceIn(0, 100),
            timerMinutes = request.timerMinutes.coerceAtLeast(0),
            fadeOutSeconds = request.fadeOutSeconds.coerceAtLeast(0),
            endsAt = wallClockEnd(),
        )
        onPlaying()
        armTimer()
        publish()
    }

    private fun changeSound(sound: SleepSound) {
        if (state.value.sound == sound) return
        state.update { it.copy(sound = sound) }
        if (state.value.isActive) engine.setSound(sound)
        publish()
    }

    private fun changeVolume(percent: Int) {
        val p = percent.coerceIn(0, 100)
        state.update { it.copy(volumePercent = p) }
        engine.setVolume(p)
    }

    private fun changeTimer(minutes: Int) {
        val current = state.value
        when (current.status) {
            SoundStatus.PLAYING -> {
                deadline = SleepTimerMath.endAt(monotonicNow(), minutes)
                state.value = current.copy(timerMinutes = minutes.coerceAtLeast(0), endsAt = wallClockEnd(), fadingOut = false)
                engine.fadeTo(1f, RECOVER_FADE_MILLIS)
                armTimer()
            }
            SoundStatus.PAUSED -> state.value = current.copy(
                timerMinutes = minutes.coerceAtLeast(0),
                remainingMillis = if (minutes > 0) minutes * 60_000L else null,
            )
            SoundStatus.IDLE -> state.value = current.copy(timerMinutes = minutes.coerceAtLeast(0))
        }
        publish()
    }

    private fun changeFade(seconds: Int) {
        state.update { it.copy(fadeOutSeconds = seconds.coerceAtLeast(0)) }
        if (state.value.isPlaying && !state.value.fadingOut) armTimer()
    }

    private fun extendTimer() {
        val current = state.value
        if (!current.isActive) return
        when (current.status) {
            SoundStatus.PLAYING -> {
                val end = deadline ?: return
                deadline = SleepTimerMath.extended(end, monotonicNow())
                state.value = current.copy(endsAt = wallClockEnd(), fadingOut = false)
                engine.fadeTo(1f, RECOVER_FADE_MILLIS)
                armTimer()
            }
            SoundStatus.PAUSED -> {
                val remaining = current.remainingMillis ?: return
                state.value = current.copy(remainingMillis = remaining + SleepTimerMath.EXTEND_MINUTES * 60_000L)
            }
            SoundStatus.IDLE -> Unit
        }
        publish()
    }

    private fun pausePlayback() {
        val current = state.value
        if (current.status != SoundStatus.PLAYING) return
        timerJob?.cancel()
        val left = deadline?.let { SleepTimerMath.remaining(it, monotonicNow()) }
        deadline = null
        state.value = current.copy(
            status = SoundStatus.PAUSED,
            remainingMillis = left,
            endsAt = null,
            fadingOut = false,
        )
        engine.fadeTo(0f, QUICK_FADE_MILLIS)
        scope.launch {
            delay(QUICK_FADE_MILLIS.toLong())
            if (state.value.status == SoundStatus.PAUSED) engine.stop()
        }
        releaseSystemResources()
        pauseJob = scope.launch {
            delay(SleepTimerMath.PAUSE_TIMEOUT_MILLIS)
            if (state.value.status == SoundStatus.PAUSED) stopPlayback(fadeMillis = 0)
        }
        publish()
    }

    private fun resumePlayback() {
        val current = state.value
        if (current.status != SoundStatus.PAUSED) return
        pauseJob?.cancel()
        if (!requestFocus()) return
        if (!engine.start(current.sound, current.volumePercent, SleepTimerMath.FADE_IN_MILLIS)) {
            finish()
            return
        }
        deadline = current.remainingMillis?.let { monotonicNow() + it }
        state.value = current.copy(status = SoundStatus.PLAYING, endsAt = wallClockEnd(), remainingMillis = null)
        onPlaying()
        armTimer()
        publish()
    }

    /** Fades out quickly, releases everything and ends the service. */
    private fun stopPlayback(fadeMillis: Int = QUICK_FADE_MILLIS) {
        timerJob?.cancel()
        pauseJob?.cancel()
        if (!state.value.isActive) {
            finish()
            return
        }
        if (stopJob?.isActive == true) return
        engine.fadeTo(0f, fadeMillis)
        stopJob = scope.launch {
            if (fadeMillis > 0 && engine.isRunning) delay(fadeMillis.toLong() + 60)
            finish()
        }
    }

    /** Timer: fade so the sound is silent exactly at the end, then stop. */
    private fun armTimer() {
        timerJob?.cancel()
        val end = deadline ?: return
        timerJob = scope.launch {
            val now = monotonicNow()
            val fadeStart = SleepTimerMath.fadeStartAt(end, state.value.fadeOutSeconds, now)
            delay((fadeStart - now).coerceAtLeast(0))
            val fadeMillis = (end - monotonicNow()).coerceAtLeast(0).toInt()
            state.update { it.copy(fadingOut = true) }
            publish()
            engine.fadeTo(0f, fadeMillis)
            delay(fadeMillis.toLong() + 80)
            SleepTrace.i("Sleep timer ended")
            finish()
        }
    }

    private fun monotonicNow(): Long = SystemClock.elapsedRealtime()

    /** Wall-clock time the timer ends (for display), or null without a timer. */
    private fun wallClockEnd(): Long? = deadline?.let { System.currentTimeMillis() + (it - monotonicNow()) }

    private fun finish() {
        deadline = null
        timerJob?.cancel()
        pauseJob?.cancel()
        engine.stop()
        releaseSystemResources()
        session?.let { s ->
            runCatching {
                s.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, 0, 0f).build())
                s.isActive = false
            }
        }
        state.update { it.copy(status = SoundStatus.IDLE, endsAt = null, remainingMillis = null, fadingOut = false) }
        if (foreground) {
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            foreground = false
        }
        stopSelfSafely()
    }

    private fun stopSelfSafely() {
        runCatching { stopSelf() }
    }

    // ---------------------------------------------------------------------------------------
    // System resources
    // ---------------------------------------------------------------------------------------

    private fun requestFocus(): Boolean {
        val manager = audioManager ?: return true
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setWillPauseWhenDucked(false)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
            .also { focusRequest = it }
        return runCatching { manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }.getOrDefault(false)
    }

    private fun onPlaying() {
        acquireWakeLock()
        if (!noisyRegistered) {
            runCatching {
                ContextCompat.registerReceiver(this, noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
                noisyRegistered = true
            }
        }
        ensureSession().isActive = true
    }

    private fun releaseSystemResources() {
        focusRequest?.let { request -> runCatching { audioManager?.abandonAudioFocusRequest(request) } }
        if (noisyRegistered) {
            runCatching { unregisterReceiver(noisyReceiver) }
            noisyRegistered = false
        }
        wakeLock?.let { lock -> runCatching { if (lock.isHeld) lock.release() } }
        wakeLock = null
    }

    /** The audio thread must keep running with the screen off; bounded by the timer (or 12 h). */
    private fun acquireWakeLock() {
        val timeout = deadline?.let { it - monotonicNow() + WAKE_LOCK_MARGIN_MILLIS } ?: MAX_WAKE_LOCK_MILLIS
        runCatching {
            val lock = wakeLock ?: getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
                ?.also { it.setReferenceCounted(false); wakeLock = it }
            lock?.acquire(timeout.coerceIn(60_000L, MAX_WAKE_LOCK_MILLIS))
        }
    }

    private fun ensureSession(): MediaSession = session ?: MediaSession(this, SESSION_TAG).also { s ->
        s.setCallback(
            object : MediaSession.Callback() {
                override fun onPlay() = resumePlayback()
                override fun onPause() = pausePlayback()
                override fun onStop() = stopPlayback()
                override fun onCustomAction(action: String, extras: Bundle?) {
                    when (action) {
                        CUSTOM_EXTEND -> extendTimer()
                        CUSTOM_STOP -> stopPlayback()
                    }
                }
            },
        )
        s.setSessionActivity(contentIntent())
        session = s
    }

    // ---------------------------------------------------------------------------------------
    // Notification + media session
    // ---------------------------------------------------------------------------------------

    /** startForegroundService() requires startForeground() within seconds; false if the system refused. */
    private fun enterForeground(): Boolean {
        if (foreground) return true
        SleepChannels.ensure(this)
        return try {
            ServiceCompat.startForeground(this, SleepChannels.ID_SOUNDS, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            foreground = true
            true
        } catch (e: RuntimeException) {
            // E.g. started from the background without an exemption: give up quietly.
            SleepTrace.e("Sleep sounds could not start in the foreground", e)
            stopSelfSafely()
            false
        }
    }

    /** Pushes the state to the media session and the notification. */
    private fun publish() {
        val current = state.value
        if (!current.isActive) return
        session?.let { s ->
            runCatching {
                s.setMetadata(
                    MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, getString(SoundCatalog.nameRes(current.sound)))
                        .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.sleep_sounds_title))
                        .build(),
                )
                s.setPlaybackState(playbackState(current))
            }
        }
        if (foreground) {
            runCatching {
                getSystemService(android.app.NotificationManager::class.java)?.notify(SleepChannels.ID_SOUNDS, buildNotification())
            }
        }
    }

    private fun playbackState(current: SoundPlaybackState): PlaybackState {
        val playing = current.status == SoundStatus.PLAYING
        val builder = PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY)
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (playing) 1f else 0f)
        if (current.endsAt != null || current.remainingMillis != null) {
            builder.addCustomAction(
                PlaybackState.CustomAction.Builder(CUSTOM_EXTEND, getString(R.string.sleep_sounds_extend), R.drawable.sleep_ic_add_time).build(),
            )
        }
        builder.addCustomAction(PlaybackState.CustomAction.Builder(CUSTOM_STOP, getString(R.string.sleep_sounds_stop), R.drawable.sleep_ic_stop).build())
        return builder.build()
    }

    private fun buildNotification(): Notification {
        val current = state.value
        val formatters = runCatching { UiFormatters.from(this, regionSnapshot) }.getOrNull()
        val title = if (current.isActive) getString(SoundCatalog.nameRes(current.sound)) else getString(R.string.sleep_sounds_title)
        val text = when {
            !current.isActive -> getString(R.string.sleep_sounds_starting)
            current.status == SoundStatus.PAUSED -> getString(R.string.sleep_sounds_paused)
            current.fadingOut -> getString(R.string.sleep_sounds_fading)
            current.endsAt != null && formatters != null -> getString(R.string.sleep_sounds_stops_at, formatters.time.time(current.endsAt, ZoneId.systemDefault()))
            else -> getString(R.string.sleep_sounds_until_stopped)
        }
        val builder = Notification.Builder(this, SleepChannels.SOUNDS)
            .setSmallIcon(DsR.drawable.ds_ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent())
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(current.isActive)
            .setShowWhen(false)
        if (current.status == SoundStatus.PLAYING && current.endsAt != null && !current.fadingOut) {
            builder.setWhen(current.endsAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        }
        val style = Notification.MediaStyle()
        session?.let { style.setMediaSession(it.sessionToken) }
        if (current.isActive) {
            val playing = current.status == SoundStatus.PLAYING
            val actions = listOfNotNull(
                action(
                    if (playing) R.drawable.sleep_ic_pause else R.drawable.sleep_ic_play,
                    getString(if (playing) R.string.sleep_sounds_pause else R.string.sleep_sounds_resume),
                    if (playing) ACTION_PAUSE else ACTION_RESUME,
                ),
                if (current.endsAt != null || current.remainingMillis != null) {
                    action(R.drawable.sleep_ic_add_time, getString(R.string.sleep_sounds_extend), ACTION_EXTEND)
                } else {
                    null
                },
                action(R.drawable.sleep_ic_stop, getString(R.string.sleep_sounds_stop), ACTION_STOP),
            )
            actions.forEach(builder::addAction)
            // Compact view (collapsed notification): pause/play and stop.
            style.setShowActionsInCompactView(0, actions.lastIndex)
        }
        builder.style = style
        return builder.build()
    }

    private fun action(icon: Int, title: String, action: String): Notification.Action = Notification.Action.Builder(
        Icon.createWithResource(this, icon),
        title,
        PendingIntent.getService(this, action.hashCode(), Intent(this, SleepSoundService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
    ).build()

    /** Tapping the notification (or the media controls) opens the sleep sounds screen. */
    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        REQUEST_OPEN,
        MainIntents.openRoute(this, MainIntents.ROUTE_SLEEP_SOUNDS),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private suspend fun lastRequest(): PlayRequest {
        val settings = runCatching { withTimeoutOrNull(SETTINGS_TIMEOUT_MILLIS) { appGraph().settings.current() } }.getOrNull()
        if (settings != null) regionSnapshot = settings.region
        return PlayRequest.from(settings?.sleepSounds ?: SleepSoundSettings())
    }

    private fun requestFrom(intent: Intent): PlayRequest? {
        val sound = intent.getStringExtra(EXTRA_SOUND)?.let { name -> SleepSound.entries.firstOrNull { it.name == name } } ?: return null
        scope.launch {
            runCatching { withTimeoutOrNull(SETTINGS_TIMEOUT_MILLIS) { appGraph().settings.current() } }.getOrNull()?.let {
                regionSnapshot = it.region
                publish()
            }
        }
        return PlayRequest(
            sound = sound,
            volumePercent = intent.getIntExtra(EXTRA_VOLUME, 50),
            timerMinutes = intent.getIntExtra(EXTRA_TIMER, 30),
            fadeOutSeconds = intent.getIntExtra(EXTRA_FADE, 60),
        )
    }

    companion object {
        internal const val ACTION_PLAY = "io.github.tweeter042.alarmclock.sleep.sounds.PLAY"
        internal const val ACTION_PLAY_LAST = "io.github.tweeter042.alarmclock.sleep.sounds.PLAY_LAST"
        internal const val ACTION_PAUSE = "io.github.tweeter042.alarmclock.sleep.sounds.PAUSE"
        internal const val ACTION_RESUME = "io.github.tweeter042.alarmclock.sleep.sounds.RESUME"
        internal const val ACTION_EXTEND = "io.github.tweeter042.alarmclock.sleep.sounds.EXTEND"
        internal const val ACTION_STOP = "io.github.tweeter042.alarmclock.sleep.sounds.STOP"
        private const val EXTRA_SOUND = "io.github.tweeter042.alarmclock.sleep.sounds.extra.SOUND"
        private const val EXTRA_VOLUME = "io.github.tweeter042.alarmclock.sleep.sounds.extra.VOLUME"
        private const val EXTRA_TIMER = "io.github.tweeter042.alarmclock.sleep.sounds.extra.TIMER"
        private const val EXTRA_FADE = "io.github.tweeter042.alarmclock.sleep.sounds.extra.FADE"
        private const val CUSTOM_EXTEND = "extend"
        private const val CUSTOM_STOP = "stop"
        private const val SESSION_TAG = "AlarmClockSleepSounds"
        private const val WAKE_LOCK_TAG = "AlarmClock:SleepSounds"
        private const val REQUEST_OPEN = 0x51EE_0301
        private const val QUICK_FADE_MILLIS = 400
        private const val RECOVER_FADE_MILLIS = 1_500
        private const val SETTINGS_TIMEOUT_MILLIS = 3_000L
        private const val WAKE_LOCK_MARGIN_MILLIS = 2 * 60_000L
        private const val MAX_WAKE_LOCK_MILLIS = 12 * 60 * 60_000L

        /** Starts [request] (call with startForegroundService). */
        fun playIntent(context: Context, request: PlayRequest): Intent = Intent(context, SleepSoundService::class.java)
            .setAction(ACTION_PLAY)
            .putExtra(EXTRA_SOUND, request.sound.name)
            .putExtra(EXTRA_VOLUME, request.volumePercent)
            .putExtra(EXTRA_TIMER, request.timerMinutes)
            .putExtra(EXTRA_FADE, request.fadeOutSeconds)

        /** Starts the sound, volume and timer last used (bedtime reminder action). */
        fun playLastIntent(context: Context): Intent = Intent(context, SleepSoundService::class.java).setAction(ACTION_PLAY_LAST)

        internal fun commandIntent(context: Context, action: String): Intent = Intent(context, SleepSoundService::class.java).setAction(action)
    }
}
