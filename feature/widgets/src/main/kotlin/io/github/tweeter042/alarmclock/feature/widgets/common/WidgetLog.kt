package io.github.tweeter042.alarmclock.feature.widgets.common

import android.util.Log

/** Logging for this module (tag `AlarmClock/Widgets`). Never logs labels or other personal data. */
internal object WidgetLog {
    private const val TAG = "AlarmClock/Widgets"

    fun i(message: String) {
        Log.i(TAG, message)
    }

    fun w(message: String, error: Throwable? = null) {
        if (error == null) Log.w(TAG, message) else Log.w(TAG, "$message (${error.javaClass.simpleName})")
    }

    fun e(message: String, error: Throwable? = null) {
        Log.e(TAG, message, error)
    }
}
