package io.github.tweeter042.alarmclock.feature.connected.internal

import android.content.Context
import android.os.UserManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Log tags of this module (`AlarmClock/<Area>`). Never log tokens, names, labels or ids of user data. */
internal object ConnLog {
    const val SMART_THINGS = "AlarmClock/SmartThings"
    const val SUNRISE = "AlarmClock/Sunrise"
    const val WEAR = "AlarmClock/Wear"
    const val HEALTH = "AlarmClock/Health"
    const val MUSIC = "AlarmClock/Music"
    const val HOOKS = "AlarmClock/Connected"

    fun i(tag: String, message: String) {
        runCatching { Log.i(tag, message) }
    }

    fun w(tag: String, message: String, error: Throwable? = null) {
        runCatching { Log.w(tag, if (error == null) message else "$message (${describe(error)})") }
    }

    fun e(tag: String, message: String, error: Throwable? = null) {
        runCatching { Log.e(tag, if (error == null) message else "$message (${describe(error)})") }
    }

    /** Exception class only: messages can contain URLs or ids. */
    fun describe(error: Throwable): String = error.javaClass.simpleName
}

private class Box<T>(val value: T)

/**
 * Runs [block] bounded by [timeoutMillis]. A timeout or any failure is logged and returns null;
 * only the caller's own cancellation propagates. Every integration call on an alarm path goes
 * through this (an integration must never delay or stop a ring).
 */
internal suspend fun <T> guarded(tag: String, what: String, timeoutMillis: Long, block: suspend () -> T): T? = try {
    val result = withTimeoutOrNull(timeoutMillis) { Box(block()) }
    if (result == null) ConnLog.w(tag, "$what timed out after $timeoutMillis ms")
    result?.value
} catch (e: CancellationException) {
    throw e
} catch (t: Throwable) {
    ConnLog.w(tag, "$what failed", t)
    null
}

/** [guarded] for calls without a result: true if [block] completed in time. */
internal suspend fun guardedRun(tag: String, what: String, timeoutMillis: Long, block: suspend () -> Unit): Boolean =
    guarded(tag, what, timeoutMillis) { block(); true } ?: false

/**
 * Like [runCatching] for suspend code, but never swallows the caller's cancellation (a cancelled
 * coroutine must stop instead of reporting a failed integration).
 */
internal suspend fun <T> catching(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (t: Throwable) {
    Result.failure(t)
}

/** False before the first unlock after a reboot (Direct Boot): no secrets, no credential storage. */
internal fun Context.isUserUnlockedSafe(): Boolean =
    runCatching { getSystemService(UserManager::class.java)?.isUserUnlocked ?: true }.getOrDefault(true)
