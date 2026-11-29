package io.github.tweeter042.alarmclock.wear.sync

import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingSnoozed
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeRequest
import io.github.tweeter042.alarmclock.shared.wear.WearStopwatchPayload
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload
import io.github.tweeter042.alarmclock.wear.WatchEngine
import io.github.tweeter042.alarmclock.wear.WatchLog
import kotlinx.serialization.KSerializer

/** A Data Layer change: [data] null = the item was deleted. */
data class ItemChange(val path: String, val data: ByteArray?)

/**
 * Routes what the phone sends (state items and messages) into the [WatchEngine]: ALARMS,
 * APPEARANCE, the phone's timers and stopwatch, ring messages, the test vibration and the phone's
 * requests for watch timers. Malformed data is logged and ignored; it never breaks the watch's own
 * schedule.
 */
class WatchSync(private val engine: WatchEngine, private val phone: PhoneLink) {

    suspend fun onItems(changes: List<ItemChange>) {
        // Newest ALARMS item wins when several arrive at once (several phones, catch-up reads).
        val alarms = changes.filter { it.path == WearPaths.ALARMS }
        if (alarms.isNotEmpty()) {
            val decoded = alarms.map { change -> change.data?.let { decode(WearAlarmsPayload.serializer(), it, "alarms") } }
            if (alarms.all { it.data == null }) {
                engine.applyAlarms(null)
            } else {
                decoded.filterNotNull().maxByOrNull { it.generatedAt }?.let { engine.applyAlarms(it) }
            }
        }
        changes.lastOrNull { it.path == WearPaths.APPEARANCE }?.let { change ->
            if (change.data == null) {
                engine.applyAppearance(null)
            } else {
                decode(WearAppearancePayload.serializer(), change.data, "appearance")?.let { engine.applyAppearance(it) }
            }
        }
        // The phone's own timers ("On phone"); deleted = watch sync off.
        val phoneTimers = changes.filter { it.path == WearPaths.PHONE_TIMERS }
        if (phoneTimers.isNotEmpty()) {
            if (phoneTimers.all { it.data == null }) {
                engine.applyPhoneTimers(null)
            } else {
                phoneTimers.mapNotNull { change -> change.data?.let { decode(WearTimersPayload.serializer(), it, "phone timers") } }
                    .maxByOrNull { it.updatedAt }
                    ?.let { engine.applyPhoneTimers(it) }
            }
        }
        // The phone's copy of the shared stopwatch: taken over when newer.
        changes.filter { it.path == WearPaths.PHONE_STOPWATCH }
            .mapNotNull { change -> change.data?.let { decode(WearStopwatchPayload.serializer(), it, "phone stopwatch") } }
            .maxByOrNull { it.updatedAt }
            ?.let { engine.applyPhoneStopwatch(it) }
    }

    suspend fun onMessage(path: String, data: ByteArray) {
        when (path) {
            WearPaths.MSG_RING_STARTED -> decode(WearRingPayload.serializer(), data, "ring started")?.let { engine.phoneRingStarted(it) }
            WearPaths.MSG_RING_SNOOZED -> decode(WearRingSnoozed.serializer(), data, "ring snoozed")?.let { engine.phoneRingSnoozed(it) }
            WearPaths.MSG_RING_STOPPED -> decode(WearRingStopped.serializer(), data, "ring stopped")?.let { engine.phoneRingStopped(it) }
            WearPaths.MSG_SMART_WAKE_START -> decode(WearSmartWakeRequest.serializer(), data, "smart wake")?.let { engine.smartWakeRequested(it) }
            WearPaths.MSG_TEST_VIBRATION -> decode(WearTestVibration.serializer(), data, "test vibration")?.let { engine.testVibration(it) }
            WearPaths.MSG_TIMER_COMMAND -> decode(WearTimerCommand.serializer(), data, "timer request")?.let { engine.timerCommand(it) }
            else -> WatchLog.sync.i("Ignored message ${path.substringAfterLast('/')}")
        }
    }

    /** Reads the current state items back from the Data Layer (app start, sync screen). */
    suspend fun catchUp() {
        val items = phone.syncedItems()
        if (items.isNotEmpty()) onItems(items.map { ItemChange(it.path, it.data) })
    }

    private fun <T> decode(serializer: KSerializer<T>, data: ByteArray, what: String): T? =
        runCatching { WearCodec.decode(serializer, data) }.getOrElse {
            WatchLog.sync.w("Malformed $what from the phone", it)
            null
        }
}
