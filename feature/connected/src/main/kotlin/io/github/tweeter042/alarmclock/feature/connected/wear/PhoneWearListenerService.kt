package io.github.tweeter042.alarmclock.feature.connected.wear

import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import io.github.tweeter042.alarmclock.feature.connected.connectedServices
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives the watch's messages (path prefix /alarmclock, see the manifest) and capability
 * changes (the watch app was installed or a watch came into reach).
 *
 * Callbacks arrive on a background thread while Google Play services keeps this service bound;
 * the work is done before returning (bounded), so the process cannot be frozen half way through a
 * snooze or dismiss.
 */
class PhoneWearListenerService : WearableListenerService() {

    override fun onMessageReceived(event: MessageEvent) {
        if (!event.path.startsWith(PATH_PREFIX)) return
        val services = applicationContext.connectedServices() ?: run {
            ConnLog.w(ConnLog.WEAR, "Watch message before the connected services exist")
            return
        }
        runBlocking {
            withTimeoutOrNull(HANDLE_TIMEOUT_MILLIS) { services.watchMessages.handle(event.path, event.data) }
                ?: ConnLog.w(ConnLog.WEAR, "Watch message timed out")
        }
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        if (info.name != WearPaths.CAPABILITY_WATCH) return
        val services = applicationContext.connectedServices() ?: return
        runBlocking {
            withTimeoutOrNull(HANDLE_TIMEOUT_MILLIS) {
                services.wearBridge.refreshNodes()
                if (info.nodes.isNotEmpty()) services.wearSync.syncEverything()
            }
        }
    }

    private companion object {
        const val PATH_PREFIX = "/alarmclock"
        const val HANDLE_TIMEOUT_MILLIS = 30_000L
    }
}
