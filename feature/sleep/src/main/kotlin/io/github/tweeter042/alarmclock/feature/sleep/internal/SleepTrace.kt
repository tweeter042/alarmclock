package io.github.tweeter042.alarmclock.feature.sleep.internal

import android.content.Context
import android.os.UserManager
import android.util.Log

/**
 * Logging for :feature:sleep (tag `AlarmClock/Sleep`). Messages never contain personal data
 * (no labels, device names or sleep data), only what happened.
 */
internal object SleepTrace {
    const val TAG = "AlarmClock/Sleep"

    fun i(message: String) {
        runCatching { Log.i(TAG, message) }
    }

    fun w(message: String, error: Throwable? = null) {
        runCatching { if (error == null) Log.w(TAG, message) else Log.w(TAG, "$message (${error.javaClass.simpleName})") }
    }

    fun e(message: String, error: Throwable? = null) {
        runCatching { if (error == null) Log.e(TAG, message) else Log.e(TAG, message, error) }
    }
}

/** True once the user has unlocked the phone after boot (credential-encrypted storage, network keys). */
internal fun Context.isUserUnlockedSafe(): Boolean =
    runCatching { getSystemService(UserManager::class.java)?.isUserUnlocked ?: true }.getOrDefault(true)
