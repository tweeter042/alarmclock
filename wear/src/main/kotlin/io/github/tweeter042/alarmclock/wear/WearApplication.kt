package io.github.tweeter042.alarmclock.wear

import android.app.Application
import android.os.UserManager
import io.github.tweeter042.alarmclock.wear.ongoing.WatchNotifications
import kotlinx.coroutines.launch

/**
 * The watch app's process: holds the [WatchGraph] and re-checks the schedule whenever the process
 * starts (also in Direct Boot, for a receiver or a service), then catches up with the phone's
 * state items. Every component runs in this default process: DataStore change notifications are
 * per process.
 */
class WearApplication : Application(), WatchGraphProvider {

    override val watchGraph: WatchGraph by lazy { WatchGraph.create(this) }

    override fun onCreate() {
        super.onCreate()
        WatchNotifications.createChannels(this)
        watchGraph.scope.launch {
            runCatching { watchGraph.engine.systemEvent("app start") }
                .onFailure { WatchLog.schedule.e("Start-up check failed", it) }
            // Items the phone wrote while this app was not installed or not running arrive as no
            // change event: read them back (Play services is not available before the first unlock).
            if (getSystemService(UserManager::class.java)?.isUserUnlocked == true) {
                runCatching { watchGraph.sync.catchUp() }.onFailure { WatchLog.sync.w("Start-up catch-up failed", it) }
            }
        }
    }
}
