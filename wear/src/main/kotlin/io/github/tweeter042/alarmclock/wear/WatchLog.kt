package io.github.tweeter042.alarmclock.wear

import android.util.Log

/**
 * Logging for the watch app: tag `AlarmClock/Watch<Area>`, never personal data (no labels).
 * android.util.Log calls are swallowed in JVM unit tests (returnDefaultValues).
 */
class WatchLog private constructor(private val tag: String) {
    fun i(message: String) {
        runCatching { Log.i(tag, message) }
    }

    fun w(message: String, error: Throwable? = null) {
        runCatching { if (error == null) Log.w(tag, message) else Log.w(tag, "$message (${error.javaClass.simpleName}: ${error.message})") }
    }

    fun e(message: String, error: Throwable? = null) {
        runCatching { Log.e(tag, message, error) }
    }

    companion object {
        val store = WatchLog("AlarmClock/WatchStore")
        val sync = WatchLog("AlarmClock/WatchSync")
        val schedule = WatchLog("AlarmClock/WatchSchedule")
        val ring = WatchLog("AlarmClock/WatchRing")
        val smartWake = WatchLog("AlarmClock/WatchSmartWake")
        val clock = WatchLog("AlarmClock/WatchClock")
        val tile = WatchLog("AlarmClock/WatchTile")
        val ui = WatchLog("AlarmClock/WatchUi")
    }
}
