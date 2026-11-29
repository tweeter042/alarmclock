package io.github.tweeter042.alarmclock.feature.connected.wear

import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import io.github.tweeter042.alarmclock.feature.connected.connectedServices
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives the watch's messages (path prefix /alarmclock, see the manifest), its timer and
 * stopwatch items ([WearPaths.WATCH_TIMERS], [WearPaths.WATCH_STOPWATCH]) and capability changes
 * (the watch app was installed or a watch came into reach).
 *
 * Callbacks arrive on a background thread while Google Play services keeps this service bound;
 * the work is done before returning (bounded), so the process cannot be frozen half way through a
 * snooze or dismiss. A callback never throws.
 */
class PhoneWearListenerService : WearableListenerService() {

    override fun onMessageReceived(event: MessageEvent) {
        if (!event.path.startsWith(PATH_PREFIX)) return
        val services = applicationContext.connectedServices() ?: run {
            ConnLog.w(ConnLog.WEAR, "Watch message before the connected services exist")
            return
        }
        val path = event.path
        val data = event.data
        handle("message") { services.watchMessages.handle(path, data) }
    }

    override fun onDataChanged(events: DataEventBuffer) {
        // Copied out (frozen) before the buffer is released.
        val items = runCatching {
            events.mapNotNull { event ->
                val item = event.dataItem.freeze()
                val path = item.uri.path?.takeIf { it in WATCH_ITEMS } ?: return@mapNotNull null
                when (event.type) {
                    DataEvent.TYPE_CHANGED -> WearDataItem(path, item.uri.host.orEmpty(), item.data)
                    DataEvent.TYPE_DELETED -> WearDataItem(path, item.uri.host.orEmpty(), null)
                    else -> null
                }
            }
        }.getOrElse {
            ConnLog.w(ConnLog.WEAR, "Watch items unreadable", it)
            return
        }
        if (items.isEmpty()) return
        val services = applicationContext.connectedServices() ?: return
        handle("items") { services.clockSync.onItems(items) }
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        if (info.name != WearPaths.CAPABILITY_WATCH) return
        val services = applicationContext.connectedServices() ?: return
        val inReach = info.nodes.isNotEmpty()
        handle("capability") {
            services.wearBridge.refreshNodes()
            if (inReach) services.wearSync.syncEverything()
        }
    }

    private fun handle(what: String, block: suspend () -> Unit) {
        runCatching {
            runBlocking { withTimeoutOrNull(HANDLE_TIMEOUT_MILLIS) { block() } ?: ConnLog.w(ConnLog.WEAR, "Watch $what timed out") }
        }.onFailure { ConnLog.w(ConnLog.WEAR, "Watch $what failed", it) }
    }

    private companion object {
        const val PATH_PREFIX = "/alarmclock"
        const val HANDLE_TIMEOUT_MILLIS = 30_000L

        /** The watch's items this phone reads (registered in the manifest's DATA_CHANGED filter). */
        val WATCH_ITEMS = setOf(WearPaths.WATCH_TIMERS, WearPaths.WATCH_STOPWATCH)
    }
}
