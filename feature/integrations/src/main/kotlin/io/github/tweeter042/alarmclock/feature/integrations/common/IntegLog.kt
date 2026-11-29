package io.github.tweeter042.alarmclock.feature.integrations.common

import android.util.Log

/**
 * Logging for one integration area (tag `AlarmClock/<area>`). Messages never contain personal
 * data (no coordinates, event titles, place names or feed URLs).
 */
internal class IntegLog(area: String) {
    private val tag = "AlarmClock/$area"

    fun d(message: String) {
        runCatching { Log.d(tag, message) }
    }

    fun i(message: String) {
        runCatching { Log.i(tag, message) }
    }

    fun w(message: String, error: Throwable? = null) {
        runCatching { if (error == null) Log.w(tag, message) else Log.w(tag, "$message (${error.javaClass.simpleName})") }
    }

    fun e(message: String, error: Throwable? = null) {
        runCatching { if (error == null) Log.e(tag, message) else Log.e(tag, message, error) }
    }

    companion object {
        val weather = IntegLog("Weather")
        val holidays = IntegLog("Holidays")
        val calendar = IntegLog("Calendar")
        val speech = IntegLog("Speech")
        val briefing = IntegLog("Briefing")
        val news = IntegLog("News")
        val location = IntegLog("Location")
        val integrations = IntegLog("Integrations")
    }
}
