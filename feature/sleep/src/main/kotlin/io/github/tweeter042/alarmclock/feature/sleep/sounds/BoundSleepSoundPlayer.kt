package io.github.tweeter042.alarmclock.feature.sleep.sounds

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * [SleepSoundPlayer] backed by [SleepSoundService]: binds while the screen's ViewModel lives
 * (the idle service costs nothing), mirrors its state and forwards commands. Starting a sound
 * goes through startForegroundService so it keeps playing after the screen is left.
 */
class BoundSleepSoundPlayer(context: Context) : SleepSoundPlayer {
    private val app: Context = context.applicationContext ?: context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mirror = MutableStateFlow(SoundPlaybackState())
    private var controls: SleepSoundService.Controls? = null
    private var collector: Job? = null
    private var bound = false

    override val state: StateFlow<SoundPlaybackState> = mirror.asStateFlow()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val c = (service as? SleepSoundService.LocalBinder)?.controls ?: return
            controls = c
            collector?.cancel()
            collector = scope.launch { c.state.collect { mirror.value = it } }
        }

        override fun onServiceDisconnected(name: ComponentName?) = disconnected()

        override fun onBindingDied(name: ComponentName?) {
            disconnected()
            unbind()
            bind()
        }
    }

    init {
        bind()
    }

    override fun play(request: PlayRequest) {
        try {
            ContextCompat.startForegroundService(app, SleepSoundService.playIntent(app, request))
        } catch (e: RuntimeException) {
            SleepTrace.e("Sleep sounds could not be started", e)
        }
    }

    override fun stop() = command(SleepSoundService.ACTION_STOP) { it.stop() }
    override fun pause() = command(SleepSoundService.ACTION_PAUSE) { it.pause() }
    override fun resume() = command(SleepSoundService.ACTION_RESUME) { it.resume() }
    override fun extend() = command(SleepSoundService.ACTION_EXTEND) { it.extend() }
    override fun setSound(sound: SleepSound) = live { it.setSound(sound) }
    override fun setVolume(percent: Int) = live { it.setVolume(percent) }
    override fun setTimer(minutes: Int) = live { it.setTimer(minutes) }
    override fun setFadeOut(seconds: Int) = live { it.setFadeOut(seconds) }

    override fun close() {
        unbind()
        scope.cancel()
    }

    /** A live change: only meaningful while connected (the next play sends the full request anyway). */
    private inline fun live(block: (SleepSoundService.Controls) -> Unit) {
        controls?.let(block)
    }

    /** A command that must not get lost: through the binder when connected, else as an intent. */
    private inline fun command(action: String, block: (SleepSoundService.Controls) -> Unit) {
        val c = controls
        if (c != null) {
            block(c)
        } else if (mirror.value.isActive) {
            runCatching { app.startService(Intent(SleepSoundService.commandIntent(app, action))) }
                .onFailure { SleepTrace.w("Sleep sound command not delivered", it) }
        }
    }

    private fun bind() {
        bound = runCatching { app.bindService(Intent(app, SleepSoundService::class.java), connection, Context.BIND_AUTO_CREATE) }
            .onFailure { SleepTrace.w("Sleep sound service not bound", it) }
            .getOrDefault(false)
    }

    private fun unbind() {
        if (bound) runCatching { app.unbindService(connection) }
        bound = false
        disconnected()
    }

    private fun disconnected() {
        collector?.cancel()
        collector = null
        controls = null
        mirror.value = mirror.value.copy(status = SoundStatus.IDLE, endsAt = null, remainingMillis = null, fadingOut = false)
    }
}
