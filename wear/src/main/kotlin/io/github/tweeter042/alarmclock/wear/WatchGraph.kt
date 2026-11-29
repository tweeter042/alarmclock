package io.github.tweeter042.alarmclock.wear

import android.content.Context
import io.github.tweeter042.alarmclock.wear.data.DataStoreWatchStore
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.data.WatchStore
import io.github.tweeter042.alarmclock.wear.schedule.AlarmRegistrar
import io.github.tweeter042.alarmclock.wear.schedule.AndroidAlarmRegistrar
import io.github.tweeter042.alarmclock.wear.sync.GmsPhoneLink
import io.github.tweeter042.alarmclock.wear.sync.PhoneCommands
import io.github.tweeter042.alarmclock.wear.sync.PhoneLink
import io.github.tweeter042.alarmclock.wear.sync.WatchSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Manual DI for the watch app: one instance per process (held by [WearApplication]). Everything
 * here works in Direct Boot (device-protected storage, no network).
 */
class WatchGraph(
    val clock: WatchClock,
    val store: WatchStore,
    val phone: PhoneLink,
    val registrar: AlarmRegistrar,
    hosts: (WatchGraph) -> EngineHosts,
    /** Process-wide scope for work that outlives a screen (sends after a button press). */
    val scope: CoroutineScope,
) {
    val engine: WatchEngine = WatchEngine(store, phone, registrar, hosts(this), clock)

    /** The latest stored state for code that cannot suspend (notification builders); null until read. */
    val snapshot: StateFlow<WatchState?> = store.state.stateIn(scope, SharingStarted.Eagerly, null)

    /** [snapshot]'s current value (for a first frame before the store emits). */
    fun latest(): WatchState? = snapshot.value
    val sync: WatchSync = WatchSync(engine, phone)
    val commands: PhoneCommands = PhoneCommands(engine, phone)

    companion object {
        fun create(context: Context): WatchGraph {
            val app = context.applicationContext ?: context
            val clock = SystemWatchClock(app)
            val registrar = AndroidAlarmRegistrar(app, clock::now)
            return WatchGraph(
                clock = clock,
                store = DataStoreWatchStore(app, CoroutineScope(SupervisorJob() + Dispatchers.IO)),
                phone = GmsPhoneLink(app),
                registrar = registrar,
                hosts = { AndroidEngineHosts(app, registrar) },
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            )
        }
    }
}

/** Supplies the process-wide [WatchGraph] (implemented by [WearApplication]). */
interface WatchGraphProvider {
    val watchGraph: WatchGraph
}

/** The watch graph from any context of this app. */
fun Context.watchGraph(): WatchGraph {
    val app = applicationContext
    if (app is WatchGraphProvider) return app.watchGraph
    return FallbackGraph.get(app ?: this)
}

/** Used only if the Application is not a [WatchGraphProvider] (tests with a plain Application). */
private object FallbackGraph {
    @Volatile private var graph: WatchGraph? = null

    fun get(context: Context): WatchGraph = graph ?: synchronized(this) {
        graph ?: WatchGraph.create(context).also { graph = it }
    }
}
