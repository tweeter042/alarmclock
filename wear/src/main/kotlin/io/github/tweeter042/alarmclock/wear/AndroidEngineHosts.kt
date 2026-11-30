package io.github.tweeter042.alarmclock.wear

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ongoing.OngoingNotifier
import io.github.tweeter042.alarmclock.wear.ongoing.WatchNotifications
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import io.github.tweeter042.alarmclock.wear.ring.RingBook
import io.github.tweeter042.alarmclock.wear.ring.TestVibration
import io.github.tweeter042.alarmclock.wear.ring.WatchRingService
import io.github.tweeter042.alarmclock.wear.schedule.AlarmRegistrar
import io.github.tweeter042.alarmclock.wear.schedule.SmartWakeTarget
import io.github.tweeter042.alarmclock.wear.smartwake.SmartWakeService
import io.github.tweeter042.alarmclock.wear.surfaces.Surfaces
import io.github.tweeter042.alarmclock.wear.ui.theme.WatchLocale

/**
 * The engine's Android side: the ring and smart-wake foreground services, tile, complication,
 * ongoing notifications and the app language.
 *
 * A foreground service can only be started from the background in allowed moments (an exact alarm
 * just fired, a button was pressed). When a phone message wants the watch to ring and Android
 * refuses, an exact alarm a moment later ("kick") starts it instead.
 */
class AndroidEngineHosts(
    context: Context,
    private val registrar: AlarmRegistrar,
) : EngineHosts {
    private val appContext = context.applicationContext ?: context
    private val ongoing = OngoingNotifier(appContext)
    private val testVibration by lazy { TestVibration(appContext) }

    @Volatile private var lastKickAt = 0L

    override fun ringsChanged(book: RingBook) {
        if (!book.anyRinging || WatchRingService.isRunning) return
        if (!startForeground(WatchRingService.startIntent(appContext))) kick()
    }

    override fun repostRing(book: RingBook, seq: Long) {
        // A running service posts it again; a service that is not running posts it when it starts.
        if (WatchRingService.isRunning) WatchRingService.repost(seq) else ringsChanged(book)
    }

    override fun startSmartWake(target: SmartWakeTarget) {
        if (!startForeground(SmartWakeService.startIntent(appContext, target))) kick()
    }

    override fun surfacesChanged(state: WatchState) {
        Surfaces.refresh(appContext, state)
        ongoing.refresh(state)
    }

    override fun testVibration(test: WearTestVibration, language: String) {
        testVibration.play(test, language)
    }

    override fun languageChanged(language: String) {
        WatchLocale.apply(appContext, language)
        // Channel names show in the watch's notification settings: keep them in the app language.
        WatchNotifications.createChannels(WatchLocale.localized(appContext, language))
    }

    /** At most one kick every few seconds (if even the kick cannot start the service, do not loop). */
    private fun kick() {
        val now = System.currentTimeMillis()
        if (now - lastKickAt < KICK_SPACING_MILLIS) return
        lastKickAt = now
        registrar.kick(KICK_DELAY_MILLIS)
    }

    private fun startForeground(intent: Intent): Boolean = try {
        ContextCompat.startForegroundService(appContext, intent)
        true
    } catch (e: IllegalStateException) {
        // ForegroundServiceStartNotAllowedException (API 31+) is an IllegalStateException.
        WatchLog.ring.w("Foreground start refused; kicking with an exact alarm", e)
        false
    } catch (e: SecurityException) {
        WatchLog.ring.w("Foreground start not permitted", e)
        false
    }

    private companion object {
        const val KICK_DELAY_MILLIS = 500L
        const val KICK_SPACING_MILLIS = 10_000L
    }
}
