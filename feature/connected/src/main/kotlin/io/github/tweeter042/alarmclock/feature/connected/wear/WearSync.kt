package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the watch in step with the phone:
 * - alarms after every reschedule (engine hook), coalesced so a burst of edits is one push, and
 *   after a change of the app language, 12/24 h or numerals (the watch's language, time format and
 *   repeat summaries come with the alarms);
 * - the appearance whenever the theme or palette changes (and "watch theme follows phone");
 * - everything when sync is switched back on or a watch with the app appears.
 *
 * The watch always gets the dark variant of the phone's palette (an OLED watch face).
 */
internal class WearSync(
    private val bridge: PhoneWearBridge,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    private val watchChanges: () -> kotlinx.coroutines.flow.Flow<Unit>,
) {
    private class AlarmsRequest(val alarms: List<Alarm>?, val next: NextAlarm?, val force: Boolean)

    private val requests = Channel<AlarmsRequest>(Channel.CONFLATED)
    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            for (request in requests) {
                // Coalesce bursts (several edits in a row reschedule several times).
                delay(COALESCE_MILLIS)
                val latest = requests.tryReceive().getOrNull() ?: request
                bridge.pushAlarms(latest.alarms, latest.next, latest.force || request.force)
            }
        }
        scope.launch {
            settings.settings
                .map { AppearanceKey.of(it) }
                .distinctUntilChanged()
                .catch { e -> if (e is CancellationException) throw e else ConnLog.w(ConnLog.WEAR, "Settings unreadable", e) }
                .collect { key -> bridge.pushAppearance(key.themeId, key.paletteId, dark = true, force = false) }
        }
        scope.launch {
            settings.settings
                .map { it.watch.syncEnabled }
                .distinctUntilChanged()
                .drop(1)
                .catch { e -> if (e is CancellationException) throw e }
                .collect { enabled -> if (enabled) requestAlarms(force = true) else bridge.pushAlarms(null, null, force = true) }
        }
        scope.launch {
            // The watch takes its language, 12/24 h and repeat summaries from the ALARMS item, and the
            // engine does not reschedule for these settings: push it again when they change (the
            // 12/24 h system setting arrives as a time change, which reschedules). An unchanged
            // payload is not pushed.
            settings.settings
                .map { it.region }
                .distinctUntilChanged()
                .drop(1)
                .catch { e -> if (e is CancellationException) throw e }
                .collect { requestAlarms() }
        }
        scope.launch {
            runCatching {
                watchChanges().collect {
                    ConnLog.i(ConnLog.WEAR, "Watches changed")
                    bridge.refreshNodes()
                    requestAlarms(force = true)
                    forceAppearance()
                }
            }
        }
    }

    /** From the engine hook (every reschedule). */
    fun requestAlarms(alarms: List<Alarm>? = null, next: NextAlarm? = null, force: Boolean = false) {
        requests.trySend(AlarmsRequest(alarms, next, force))
    }

    /** The watch asked for everything (REQUEST_SYNC) or a watch appeared: push now. */
    suspend fun syncEverything() {
        bridge.pushAlarms(null, null, force = true)
        forceAppearance()
    }

    private suspend fun forceAppearance() {
        val key = AppearanceKey.of(settings.current())
        bridge.pushAppearance(key.themeId, key.paletteId, dark = true, force = true)
    }

    private data class AppearanceKey(val themeId: ThemeId, val paletteId: String, val follows: Boolean, val sync: Boolean) {
        companion object {
            fun of(s: AppSettings) = AppearanceKey(
                themeId = s.appearance.themeId,
                paletteId = s.appearance.paletteIdFor(s.appearance.themeId),
                follows = s.watch.themeFollowsPhone,
                sync = s.watch.syncEnabled,
            )
        }
    }

    private companion object {
        const val COALESCE_MILLIS = 750L
    }
}
