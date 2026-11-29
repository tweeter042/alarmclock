package io.github.tweeter042.alarmclock.feature.connected.wear

import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.repository.StopwatchRepository
import io.github.tweeter042.alarmclock.core.model.repository.TimerRepository
import io.github.tweeter042.alarmclock.core.model.service.PhoneClockControl
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.core.model.service.WatchTimers
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.catching
import io.github.tweeter042.alarmclock.feature.connected.internal.guarded
import io.github.tweeter042.alarmclock.feature.connected.internal.guardedRun
import io.github.tweeter042.alarmclock.shared.wear.StopwatchSync
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearStopwatchPayload
import io.github.tweeter042.alarmclock.shared.wear.WearTimerCommand
import io.github.tweeter042.alarmclock.shared.wear.WearTimersPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The phone side of the timer and stopwatch sync (protocol: shared:wearprotocol ClockSync.kt).
 *
 * - Publishes the phone's own timers ([WearPaths.PHONE_TIMERS]) and its copy of the shared
 *   stopwatch ([WearPaths.PHONE_STOPWATCH]) after every change, whoever made it (screens,
 *   notifications, the engine ringing a timer, widgets); unchanged ones are not pushed again.
 * - Keeps the watch's own timers ([WearPaths.WATCH_TIMERS]) for the phone's timer screen
 *   ([watchTimers]: connected while the watch that published them is in reach) and sends that
 *   watch the screen's requests ([sendTimerAction], [WearPaths.MSG_TIMER_COMMAND]).
 * - Applies the watch's requests for phone timers ([applyWatchRequest]) and takes over the
 *   watch's stopwatch when it is newer ([StopwatchSync.shouldAdopt]), both through
 *   [PhoneClockControl]: feature:clock's code, as if done on the phone.
 *
 * Watch sync off (Settings › Galaxy Watch) disables all of it: both items are removed, the watch's
 * items and requests are ignored and the screen shows no watch timers. With several watches, the
 * one that published its timers last is shown. Nothing here is on the ring path; every call is
 * bounded and never throws.
 *
 * @param watchNodes reachable watches with the app (the bridge's list; refreshed when collected).
 */
internal class PhoneClockSync(
    private val dataLayer: WearDataLayer,
    private val settings: SettingsRepository,
    private val timers: TimerRepository?,
    private val stopwatch: StopwatchRepository?,
    private val control: () -> PhoneClockControl,
    private val watchNodes: () -> Flow<List<WearNode>>,
    private val refreshNodes: suspend () -> List<WearNode>,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val publishDebounceMillis: Long = PUBLISH_DEBOUNCE_MILLIS,
) {
    /** The watch's timers item and the watch that wrote it. */
    private class WatchItem(val nodeId: String, val payload: WearTimersPayload)

    /** What the phone has to publish. */
    private data class Local(val enabled: Boolean, val timers: List<TimerModel>?, val stopwatch: StopwatchState?, val generation: Int)

    private val watchItem = MutableStateFlow<WatchItem?>(null)
    private val started = AtomicBoolean(false)

    /** Bumped to push both items again although they did not change (a watch appeared). */
    private val generation = MutableStateFlow(0)

    @Volatile private var lastTimers: WearTimersPayload? = null

    @Volatile private var lastStopwatch: WearStopwatchPayload? = null

    @Volatile private var lastGeneration = 0

    @Volatile private var removed = false

    private val syncEnabled: Flow<Boolean>
        get() = settings.settings.map { it.watch.syncEnabled }.distinctUntilChanged()

    /** Starts publishing and catches up with the watch's items (once; after the first unlock). */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            combine(
                syncEnabled,
                timers?.observeTimers() ?: flowOf(null),
                stopwatch?.state ?: flowOf(null),
                generation,
            ) { enabled, list, state, gen -> Local(enabled, list, state, gen) }
                // A change usually comes in a burst (the screen, then the engine): push it once.
                .debounce(publishDebounceMillis)
                .catch { e -> if (e is CancellationException) throw e else ConnLog.w(ConnLog.WEAR, "Phone clocks unreadable", e) }
                .collect { publish(it) }
        }
        // What the watch published while this process was not running.
        scope.launch { catchUp() }
        scope.launch {
            // Sync switched (back) on: read what the watch published meanwhile.
            syncEnabled.drop(1).filter { it }
                .catch { e -> if (e is CancellationException) throw e }
                .collect { catchUp() }
        }
        scope.launch {
            // A watch came into reach: read its items, push ours again.
            watchNodes().map { nodes -> nodes.map { it.id }.toSet() }.distinctUntilChanged()
                .catch { e -> if (e is CancellationException) throw e }
                .collect { ids ->
                    if (ids.isEmpty()) return@collect
                    generation.update { it + 1 }
                    catchUp()
                }
        }
    }

    // --- the watch's timers for the phone's timer screen ---------------------------------------------

    /**
     * The watch's timers as the phone's timer screen shows them ("On watch"); empty while watch
     * sync is off. Re-checks the watch connection every [NODE_REFRESH_MILLIS] while collected.
     */
    fun watchTimers(): Flow<WatchTimers> = channelFlow {
        launch {
            while (true) {
                delay(NODE_REFRESH_MILLIS)
                catching { refreshNodes() }
            }
        }
        combine(syncEnabled, watchItem, watchNodes()) { enabled, item, nodes ->
            if (!enabled || item == null) {
                WatchTimers()
            } else {
                WatchTimers(item.payload.timers.map(ClockPayloads::watchTimer), connected = nodes.any { it.id == item.nodeId })
            }
        }.distinctUntilChanged().collect { send(it) }
    }.catch { e ->
        if (e is CancellationException) throw e
        ConnLog.w(ConnLog.WEAR, "Watch timers unavailable", e)
        emit(WatchTimers())
    }

    /** A button of the phone's timer screen for watch timer [timerId]: sent to its watch. True when delivered. */
    suspend fun sendTimerAction(timerId: Long, action: RemoteTimerAction): Boolean {
        if (!enabled()) return false
        val item = watchItem.value ?: return false
        val command = WearTimerCommand(timerId, ClockPayloads.wearAction(action), clock())
        return guardedRun(ConnLog.WEAR, "Timer request to the watch", PhoneWearBridge.SEND_TIMEOUT_MILLIS) {
            dataLayer.sendMessage(item.nodeId, WearPaths.MSG_TIMER_COMMAND, WearCodec.encode(WearTimerCommand.serializer(), command))
        }
    }

    // --- from the watch ------------------------------------------------------------------------------

    /** MSG_TIMER_COMMAND: the watch's request for phone timer [timerId], applied like the timer screen. */
    suspend fun applyWatchRequest(timerId: Long, action: RemoteTimerAction): Boolean {
        if (!enabled()) return false
        return guarded(ConnLog.WEAR, "Timer request from the watch", ACTION_TIMEOUT_MILLIS) { control().applyTimerAction(timerId, action) } == true
    }

    /** The watch's items changed ([WearPaths.WATCH_TIMERS], [WearPaths.WATCH_STOPWATCH]; data null = deleted). */
    suspend fun onItems(items: List<WearDataItem>) {
        if (items.isEmpty() || !enabled()) return
        items.filter { it.path == WearPaths.WATCH_TIMERS }.forEach { item ->
            val data = item.data
            if (data == null) {
                watchItem.update { current -> if (current?.nodeId == item.sourceNodeId) null else current }
                return@forEach
            }
            val payload = decode(WearTimersPayload.serializer(), data, "watch timers") ?: return@forEach
            watchItem.update { current ->
                // The same watch's newest item wins; another watch's only when it is newer.
                if (current == null || current.nodeId == item.sourceNodeId || payload.updatedAt >= current.payload.updatedAt) {
                    WatchItem(item.sourceNodeId, payload)
                } else {
                    current
                }
            }
        }
        items.filter { it.path == WearPaths.WATCH_STOPWATCH }
            .mapNotNull { item -> item.data?.let { decode(WearStopwatchPayload.serializer(), it, "watch stopwatch") } }
            .maxByOrNull { it.updatedAt }
            ?.let { adoptStopwatch(it) }
    }

    /** Reads the watch's items back (start, sync switched on, a watch came into reach). */
    suspend fun catchUp() {
        if (!enabled()) return
        val items = listOf(WearPaths.WATCH_TIMERS, WearPaths.WATCH_STOPWATCH).flatMap { path ->
            guarded(ConnLog.WEAR, "Reading the watch's clocks", PhoneWearBridge.LOOKUP_TIMEOUT_MILLIS) { dataLayer.dataItems(path) }.orEmpty()
        }
        onItems(items)
    }

    private suspend fun adoptStopwatch(remote: WearStopwatchPayload) {
        val repository = stopwatch ?: return
        val local = guarded(ConnLog.WEAR, "Reading the stopwatch", READ_TIMEOUT_MILLIS) { repository.current() } ?: return
        if (!StopwatchSync.shouldAdopt(ClockPayloads.stopwatch(local), remote, remoteIsPhone = false)) return
        val adopted = guarded(ConnLog.WEAR, "Stopwatch from the watch", ACTION_TIMEOUT_MILLIS) {
            control().adoptStopwatch(ClockPayloads.stopwatchState(remote))
        }
        ConnLog.i(ConnLog.WEAR, "Stopwatch from the watch: ${if (adopted == true) "taken over" else "kept"}")
    }

    // --- to the watch --------------------------------------------------------------------------------

    private suspend fun publish(local: Local) {
        if (!local.enabled) {
            if (!removed) {
                val done = guardedRun(ConnLog.WEAR, "Removing the phone's clocks", PhoneWearBridge.PUSH_TIMEOUT_MILLIS) {
                    dataLayer.deleteData(WearPaths.PHONE_TIMERS)
                    dataLayer.deleteData(WearPaths.PHONE_STOPWATCH)
                }
                if (done) removed = true
                lastTimers = null
                lastStopwatch = null
            }
            return
        }
        removed = false
        val force = local.generation != lastGeneration
        lastGeneration = local.generation
        local.timers?.let { list ->
            val previous = lastTimers
            val payload = ClockPayloads.timers(list, previous, clock())
            if (force || previous == null || previous.timers != payload.timers) {
                val pushed = guardedRun(ConnLog.WEAR, "Publishing the phone's timers", PhoneWearBridge.PUSH_TIMEOUT_MILLIS) {
                    dataLayer.putData(WearPaths.PHONE_TIMERS, WearCodec.encode(WearTimersPayload.serializer(), payload))
                }
                if (pushed) lastTimers = payload
            }
        }
        local.stopwatch?.let { state ->
            val payload = ClockPayloads.stopwatch(state)
            if (force || payload != lastStopwatch) {
                val pushed = guardedRun(ConnLog.WEAR, "Publishing the stopwatch", PhoneWearBridge.PUSH_TIMEOUT_MILLIS) {
                    dataLayer.putData(WearPaths.PHONE_STOPWATCH, WearCodec.encode(WearStopwatchPayload.serializer(), payload))
                }
                if (pushed) lastStopwatch = payload
            }
        }
    }

    private suspend fun enabled(): Boolean =
        guarded(ConnLog.WEAR, "Reading the watch setting", READ_TIMEOUT_MILLIS) { settings.current().watch.syncEnabled } == true

    private fun <T> decode(serializer: KSerializer<T>, data: ByteArray, what: String): T? =
        runCatching { WearCodec.decode(serializer, data) }.getOrElse {
            ConnLog.w(ConnLog.WEAR, "Malformed $what", it)
            null
        }

    internal companion object {
        const val PUBLISH_DEBOUNCE_MILLIS = 300L
        const val NODE_REFRESH_MILLIS = 60_000L
        const val READ_TIMEOUT_MILLIS = 3_000L
        const val ACTION_TIMEOUT_MILLIS = 8_000L
    }
}
