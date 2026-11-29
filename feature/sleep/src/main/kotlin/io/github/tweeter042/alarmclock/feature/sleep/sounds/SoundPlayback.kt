package io.github.tweeter042.alarmclock.feature.sleep.sounds

import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.core.model.settings.SleepSoundSettings
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.max

enum class SoundStatus { IDLE, PLAYING, PAUSED }

/** What the sleep sound player is doing (published by [SleepSoundService]). */
data class SoundPlaybackState(
    val status: SoundStatus = SoundStatus.IDLE,
    val sound: SleepSound = SleepSound.RAIN,
    val volumePercent: Int = 50,
    /** Timer length that was chosen; 0 = play until stopped. */
    val timerMinutes: Int = 30,
    val fadeOutSeconds: Int = 60,
    /** Wall-clock time the sound stops (while playing with a timer). */
    val endsAt: Long? = null,
    /** Time left on the timer while paused. */
    val remainingMillis: Long? = null,
    /** True during the final fade-out. */
    val fadingOut: Boolean = false,
) {
    val isActive: Boolean get() = status != SoundStatus.IDLE
    val isPlaying: Boolean get() = status == SoundStatus.PLAYING
}

/** Everything needed to start a sound. */
data class PlayRequest(
    val sound: SleepSound,
    val volumePercent: Int,
    val timerMinutes: Int,
    val fadeOutSeconds: Int,
) {
    companion object {
        fun from(settings: SleepSoundSettings) = PlayRequest(settings.lastSound, settings.volumePercent, settings.timerMinutes, settings.fadeOutSeconds)
    }
}

/** The sleep sound player as the UI sees it (the bound service, or a fake in tests). */
interface SleepSoundPlayer {
    val state: StateFlow<SoundPlaybackState>
    fun play(request: PlayRequest)
    fun stop()
    fun pause()
    fun resume()
    fun setSound(sound: SleepSound)
    fun setVolume(percent: Int)
    /** Restarts the timer from now with [minutes] (0 = until stopped). */
    fun setTimer(minutes: Int)
    fun setFadeOut(seconds: Int)
    /** Adds [SleepTimerMath.EXTEND_MINUTES] to a running timer. */
    fun extend()
    /** Disconnects from the service (playback continues). */
    fun close()
}

/** Sleep timer and fade arithmetic (pure). */
object SleepTimerMath {
    /** The timer choices offered in the UI; 0 = until stopped (∞). */
    val TIMER_OPTIONS: List<Int> = listOf(15, 30, 45, 60, 90, 0)

    /** Fade-out choices in seconds (0 = stop without fading). */
    val FADE_OPTIONS: List<Int> = listOf(0, 30, 60, 180, 300)

    /** "+15 min" in the notification. */
    const val EXTEND_MINUTES = 15

    /** Sounds fade in over this long when they start or resume. */
    const val FADE_IN_MILLIS = 3_000

    /** A pause longer than this ends the session (no lingering player notification). */
    const val PAUSE_TIMEOUT_MILLIS = 15 * 60_000L

    private const val MINUTE = 60_000L

    /** Wall-clock end of a timer of [minutes] started at [now]; null for "until stopped". */
    fun endAt(now: Long, minutes: Int): Long? = if (minutes <= 0) null else now + minutes * MINUTE

    /** When the fade-out begins so that the sound is silent exactly at [endsAt]. */
    fun fadeStartAt(endsAt: Long, fadeOutSeconds: Int, now: Long): Long = max(now, endsAt - fadeOutSeconds.coerceAtLeast(0) * 1_000L)

    /** [endsAt] moved [minutes] later (from now if it already passed). */
    fun extended(endsAt: Long?, now: Long, minutes: Int = EXTEND_MINUTES): Long = max(endsAt ?: now, now) + minutes * MINUTE

    /** Timer left at [now]. */
    fun remaining(endsAt: Long, now: Long): Long = (endsAt - now).coerceAtLeast(0)

    /** The nearest offered timer choice for a stored value (settings may hold anything). */
    fun normalizeTimer(minutes: Int): Int = if (minutes <= 0) 0 else TIMER_OPTIONS.filter { it > 0 }.minBy { kotlin.math.abs(it - minutes) }

    /** The nearest offered fade choice for a stored value. */
    fun normalizeFade(seconds: Int): Int = FADE_OPTIONS.minBy { kotlin.math.abs(it - seconds.coerceAtLeast(0)) }
}
