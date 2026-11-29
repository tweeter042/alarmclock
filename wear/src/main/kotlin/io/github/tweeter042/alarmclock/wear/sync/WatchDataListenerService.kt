package io.github.tweeter042.alarmclock.wear.sync

import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Everything the phone sends: state items (ALARMS, APPEARANCE: delivered again after a reconnect)
 * and messages (RING_STARTED / RING_SNOOZED / RING_STOPPED / SMART_WAKE_START / TEST_VIBRATION),
 * plus phone reachability changes. Google Play services keeps this service bound while a callback runs, so
 * the work is done before returning (bounded) and cannot be frozen half way.
 */
class WatchDataListenerService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        // Copy out before the buffer is released.
        val changes = events.mapNotNull { event ->
            val path = event.dataItem.uri.path ?: return@mapNotNull null
            if (!path.startsWith(PATH_PREFIX)) return@mapNotNull null
            when (event.type) {
                DataEvent.TYPE_CHANGED -> ItemChange(path, event.dataItem.data)
                DataEvent.TYPE_DELETED -> ItemChange(path, null)
                else -> null
            }
        }
        if (changes.isEmpty()) return
        handle("data") { watchGraph().sync.onItems(changes) }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (!event.path.startsWith(PATH_PREFIX)) return
        val path = event.path
        val data = event.data
        handle("message") { watchGraph().sync.onMessage(path, data) }
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        if (info.name != WearPaths.CAPABILITY_PHONE) return
        val phone = info.nodes.firstOrNull { it.isNearby } ?: info.nodes.firstOrNull()
        handle("capability") {
            val graph = watchGraph()
            val wasReachable = graph.store.current().phone.reachable
            graph.engine.recordPhone(reachable = phone != null, name = phone?.displayName)
            // Back in reach after being away: make sure the schedule is current.
            if (phone != null && wasReachable == false) graph.commands.requestSync()
        }
    }

    private fun handle(what: String, block: suspend () -> Unit) {
        runCatching {
            runBlocking { withTimeoutOrNull(HANDLE_TIMEOUT_MILLIS) { block() } ?: WatchLog.sync.w("Phone $what timed out") }
        }.onFailure { WatchLog.sync.e("Phone $what failed", it) }
    }

    private companion object {
        const val PATH_PREFIX = "/alarmclock"
        const val HANDLE_TIMEOUT_MILLIS = 20_000L
    }
}
