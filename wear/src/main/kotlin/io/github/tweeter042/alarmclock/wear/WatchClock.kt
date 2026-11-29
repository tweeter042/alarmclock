package io.github.tweeter042.alarmclock.wear

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import io.github.tweeter042.alarmclock.wear.clock.StopwatchNow

/** The clocks the watch app reads (fixed in tests). */
interface WatchClock {
    /** Wall clock, epoch millis. */
    fun now(): Long

    /** Monotonic time since boot, millis. */
    fun elapsed(): Long

    /** Boots since the factory reset (tells a reboot apart for the stopwatch). */
    fun bootCount(): Int

    fun stopwatchNow(): StopwatchNow = StopwatchNow(elapsed(), now(), bootCount())
}

class SystemWatchClock(context: Context) : WatchClock {
    private val resolver = context.applicationContext.contentResolver

    override fun now(): Long = System.currentTimeMillis()

    override fun elapsed(): Long = SystemClock.elapsedRealtime()

    override fun bootCount(): Int = runCatching { Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT) }.getOrDefault(0)
}
