package io.github.tweeter042.alarmclock.feature.connected.wear

import android.content.Context
import androidx.core.content.edit
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.core.model.service.WatchTimers
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.catching
import io.github.tweeter042.alarmclock.feature.connected.internal.guarded
import io.github.tweeter042.alarmclock.feature.connected.internal.isUserUnlockedSafe
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingSnoozed
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeRequest
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

/** What the Galaxy Watch screen shows about the watch connection. */
data class WatchStatus(
    /** A status check is running. */
    val checking: Boolean = false,
    /** At least one check finished. */
    val checked: Boolean = false,
    /** False when this phone has no Wear OS support in Google Play services. */
    val wearServicesAvailable: Boolean = true,
    /** Connected watches (with or without the app). */
    val connected: List<WearNode> = emptyList(),
    /** Connected watches that have the Alarm Clock watch app. */
    val withApp: List<WearNode> = emptyList(),
    val lastSyncAt: Long? = null,
    val lastSyncFailed: Boolean = false,
) {
    /** Paired, connected watches without the app (they need the install steps). */
    val withoutApp: List<WearNode> get() = connected.filter { node -> withApp.none { it.id == node.id } }
}

/** Galaxy Watch setup used by the watch screen (implemented by [PhoneWearBridge]). */
interface WatchAccount {
    val status: StateFlow<WatchStatus>

    suspend fun refreshStatus(): WatchStatus

    /** Pushes alarms and appearance now. Returns the number of watches with the app in reach. */
    suspend fun syncNow(): Result<Int>

    /**
     * Makes the watch vibrate for a few seconds and show [label] (MSG_TEST_VIBRATION; no ring, no
     * effect on its alarms). Returns the watches reached.
     */
    suspend fun testVibration(label: String): Result<Int>
}

/** No watch with the app was reachable. */
class NoWatchException : Exception("No watch with the app is reachable")

/** Remembers when the watch last got the alarms (credential-encrypted prefs, `conn_wear`). */
internal interface WearSyncStore {
    var lastSyncAt: Long?
}

internal class MemoryWearSyncStore : WearSyncStore {
    override var lastSyncAt: Long? = null
}

internal class PrefsWearSyncStore(context: Context) : WearSyncStore {
    private val appContext = context.applicationContext ?: context
    private val prefs by lazy {
        if (appContext.isUserUnlockedSafe()) runCatching { appContext.getSharedPreferences(FILE, Context.MODE_PRIVATE) }.getOrNull() else null
    }

    override var lastSyncAt: Long?
        get() = prefs?.takeIf { it.contains(KEY) }?.getLong(KEY, 0L)
        set(value) {
            prefs?.edit { if (value == null) remove(KEY) else putLong(KEY, value) }
        }

    private companion object {
        const val FILE = "conn_wear"
        const val KEY = "last_sync_at"
    }
}

/**
 * The phone side of the Galaxy Watch bridge (protocol: shared:wearprotocol).
 *
 * - State as DataClient items: [WearPaths.ALARMS] (every alarm with its next occurrences) and
 *   [WearPaths.APPEARANCE] (theme and palette colours). Unchanged state is not pushed again.
 * - Events as messages to every reachable watch with the app (capability
 *   [WearPaths.CAPABILITY_WATCH]): ring started / snoozed / stopped, smart-wake start and the
 *   test vibration.
 * - Ring confirmations: the watch reports every ring it sounds (MSG_WATCH_RINGING, see
 *   [WatchMessageHandler]); they come out of [watchRinging] for the engine's WATCH_ONLY rings.
 *
 * - Timers and the stopwatch: [watchTimers] and [sendWatchTimerAction] for the phone's timer
 *   screen, from [PhoneClockSync] (which also publishes the phone's own timers and stopwatch).
 *
 * Every call is bounded and never throws; a watch that is away simply misses a message (the
 * watch rings from its own schedule anyway).
 *
 * @param engine the alarm engine (it may not exist yet): the rings it holds give the alarm and
 *   occurrence of a ring id this bridge has not seen start (e.g. after the phone app restarted).
 * @param clocks the timer and stopwatch sync (null: no watch timers).
 */
class PhoneWearBridge internal constructor(
    private val dataLayer: WearDataLayer,
    private val settings: SettingsRepository,
    private val payloads: WearPayloadBuilder,
    private val palette: (ThemeId, String, Boolean) -> PaletteColors,
    private val syncStore: WearSyncStore,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val engine: () -> AlarmEngine? = { null },
    private val clocks: () -> PhoneClockSync? = { null },
) : WearBridge, WatchAccount {

    private class RingRef(val alarmId: Long, val occurrenceAt: Long)

    /**
     * Ring ids the watch reported ringing. No replay: a report is only meaningful when it arrives
     * (the engine stamps it with its own clock), so a late collector must not see old ones.
     */
    private val ringingReports = MutableSharedFlow<String>(extraBufferCapacity = REPORT_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val nodesState = MutableStateFlow<List<WearNode>>(emptyList())
    private val statusState = MutableStateFlow(WatchStatus(lastSyncAt = null))
    private val rings = ConcurrentHashMap<String, RingRef>()
    private val pushLock = Mutex()

    @Volatile private var lastAlarms: WearAlarmsPayload? = null

    @Volatile private var lastAppearance: WearAppearancePayload? = null

    @Volatile private var alarmsRemoved = false

    @Volatile private var appearanceRemoved = false

    override val status: StateFlow<WatchStatus> = statusState.asStateFlow()

    override val nodes: Flow<List<WearNode>> = nodesState.asStateFlow().onStart { scope.launch { refreshNodes() } }

    // --- WearBridge --------------------------------------------------------------------------------

    override suspend fun refreshNodes(): List<WearNode> {
        val result = catching { withTimeout(LOOKUP_TIMEOUT_MILLIS) { dataLayer.watchNodes() } }
        val found = result.getOrNull()
        if (found != null) {
            nodesState.value = found
        } else {
            ConnLog.w(ConnLog.WEAR, "Watch lookup failed", result.exceptionOrNull())
            if (result.exceptionOrNull() is WearUnavailableException) nodesState.value = emptyList()
        }
        return found ?: nodesState.value
    }

    override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) {
        pushAlarms(alarms, next, force = false)
    }

    override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) {
        pushAppearance(themeId, paletteId, dark, force = false)
    }

    override suspend fun ringStarted(ring: ActiveRing) {
        rings[ring.ringId] = RingRef(ring.sourceId, ring.occurrenceAt)
        if (!tellWatch(ring)) return
        broadcast(WearPaths.MSG_RING_STARTED, WearCodec.encode(WearRingPayload.serializer(), WearPayloads.ring(ring)))
    }

    override suspend fun ringSnoozed(ringId: String, until: Long) {
        if (!settings.current().watch.syncEnabled) return
        val ref = ringRef(ringId)
        broadcast(WearPaths.MSG_RING_SNOOZED, WearCodec.encode(WearRingSnoozed.serializer(), WearPayloads.snoozed(ringId, ref.alarmId, ref.occurrenceAt, until)))
    }

    override suspend fun ringStopped(ringId: String, outcome: RingOutcome) {
        val seen = rings.remove(ringId)
        if (!settings.current().watch.syncEnabled) return
        val ref = seen ?: ringRef(ringId)
        broadcast(WearPaths.MSG_RING_STOPPED, WearCodec.encode(WearRingStopped.serializer(), WearPayloads.stopped(ringId, ref.alarmId, ref.occurrenceAt, outcome)))
    }

    override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) {
        if (!settings.current().watch.syncEnabled) return
        broadcast(WearPaths.MSG_SMART_WAKE_START, WearCodec.encode(WearSmartWakeRequest.serializer(), WearSmartWakeRequest(alarmId, occurrenceAt, windowStartAt)))
    }

    /**
     * Every watch this bridge reports ([refreshNodes]: reachable nodes with the
     * [WearPaths.CAPABILITY_WATCH] capability) runs this app's watch build, which reports every
     * ring it sounds (MSG_WATCH_RINGING). A watch without the app is never reported, so the engine
     * finds no nearby watch and rings at once; the flag itself therefore never needs a lookup
     * (the engine reads it on the ring path).
     */
    override val confirmsRinging: Boolean get() = true

    /** Ring ids the watch reports ringing, as they arrive (hot; see [WearBridge.watchRinging]). */
    override fun watchRinging(): Flow<String> = ringingReports.asSharedFlow()

    /** The watch's own timers for the phone's timer screen ("On watch"; empty while sync is off). */
    override fun watchTimers(): Flow<WatchTimers> = clocks()?.watchTimers() ?: flowOf(WatchTimers())

    /** A button of the timer screen for a watch timer: sent to the watch that owns it (MSG_TIMER_COMMAND). */
    override suspend fun sendWatchTimerAction(timerId: Long, action: RemoteTimerAction): Boolean =
        catching { clocks()?.sendTimerAction(timerId, action) == true }.getOrDefault(false)

    /** The watch rings phone ring [ringId] (MSG_WATCH_RINGING, resolved by [WatchMessageHandler]). */
    internal fun watchReportedRinging(ringId: String) {
        if (ringId.isNotBlank()) ringingReports.tryEmit(ringId)
    }

    /** Snooze with the full ring (used by the engine hooks). */
    internal suspend fun ringSnoozed(ring: ActiveRing) {
        rings[ring.ringId] = RingRef(ring.sourceId, ring.occurrenceAt)
        if (!tellWatch(ring)) return
        val until = ring.snoozedUntil ?: return
        broadcast(WearPaths.MSG_RING_SNOOZED, WearCodec.encode(WearRingSnoozed.serializer(), WearPayloads.snoozed(ring.ringId, ring.sourceId, ring.occurrenceAt, until)))
    }

    /** Stop with the full ring (used by the engine hooks). */
    internal suspend fun ringStopped(ring: ActiveRing, outcome: RingOutcome) {
        rings.remove(ring.ringId)
        if (!tellWatch(ring)) return
        broadcast(WearPaths.MSG_RING_STOPPED, WearCodec.encode(WearRingStopped.serializer(), WearPayloads.stopped(ring.ringId, ring.sourceId, ring.occurrenceAt, outcome)))
    }

    // --- WatchAccount ------------------------------------------------------------------------------

    override suspend fun refreshStatus(): WatchStatus {
        statusState.update { it.copy(checking = true, lastSyncAt = it.lastSyncAt ?: syncStore.lastSyncAt) }
        val (connected, withApp) = coroutineScope {
            val c = async { catching { withTimeout(LOOKUP_TIMEOUT_MILLIS) { dataLayer.connectedNodes() } } }
            val w = async { catching { withTimeout(LOOKUP_TIMEOUT_MILLIS) { dataLayer.watchNodes() } } }
            c.await() to w.await()
        }
        val unavailable = connected.exceptionOrNull() is WearUnavailableException || withApp.exceptionOrNull() is WearUnavailableException
        withApp.getOrNull()?.let { nodesState.value = it }
        val next = statusState.value.copy(
            checking = false,
            checked = true,
            wearServicesAvailable = !unavailable,
            connected = connected.getOrNull() ?: statusState.value.connected,
            withApp = withApp.getOrNull() ?: statusState.value.withApp,
        )
        statusState.value = next
        return next
    }

    override suspend fun syncNow(): Result<Int> {
        val alarms = pushAlarms(null, null, force = true)
        val s = settings.current()
        val theme = s.appearance.themeId
        pushAppearance(theme, s.appearance.paletteIdFor(theme), dark = true, force = true)
        val reachable = refreshNodes().size
        return alarms.map { reachable }
    }

    override suspend fun testVibration(label: String): Result<Int> {
        val payload = WearPayloads.testVibration(label, clock())
        val reached = broadcast(WearPaths.MSG_TEST_VIBRATION, WearCodec.encode(WearTestVibration.serializer(), payload))
        return if (reached == 0) Result.failure(NoWatchException()) else Result.success(reached)
    }

    // --- pushing state -------------------------------------------------------------------------------

    /** Pushes the ALARMS item (removes it while sync is off). [alarms] null = read them. */
    internal suspend fun pushAlarms(alarms: List<Alarm>?, next: NextAlarm?, force: Boolean): Result<Unit> = pushLock.withLock {
        val result = catching {
            if (!settings.current().watch.syncEnabled) {
                if (!alarmsRemoved || force) {
                    dataLayer.deleteData(WearPaths.ALARMS)
                    alarmsRemoved = true
                    lastAlarms = null
                }
                return@catching
            }
            val payload = payloads.alarmsPayload(alarms, next)
            val fingerprint = WearPayloads.fingerprint(payload)
            if (!force && fingerprint == lastAlarms) return@catching
            withTimeout(PUSH_TIMEOUT_MILLIS) {
                dataLayer.putData(WearPaths.ALARMS, WearCodec.encode(WearAlarmsPayload.serializer(), payload))
            }
            lastAlarms = fingerprint
            alarmsRemoved = false
            val at = clock()
            syncStore.lastSyncAt = at
            statusState.update { it.copy(lastSyncAt = at, lastSyncFailed = false) }
        }
        result.onFailure { error ->
            ConnLog.w(ConnLog.WEAR, "Alarm sync failed", error)
            statusState.update { it.copy(lastSyncFailed = true) }
        }
    }

    /** Pushes the APPEARANCE item; removes it when the watch should not follow the phone's theme. */
    internal suspend fun pushAppearance(themeId: ThemeId, paletteId: String, dark: Boolean, force: Boolean): Result<Unit> = pushLock.withLock {
        catching {
            val watch = settings.current().watch
            if (!watch.syncEnabled || !watch.themeFollowsPhone) {
                if (!appearanceRemoved || force) {
                    dataLayer.deleteData(WearPaths.APPEARANCE)
                    appearanceRemoved = true
                    lastAppearance = null
                }
                return@catching
            }
            val payload = WearPayloads.appearance(themeId, paletteId, dark, palette(themeId, paletteId, dark))
            if (!force && payload == lastAppearance) return@catching
            withTimeout(PUSH_TIMEOUT_MILLIS) {
                dataLayer.putData(WearPaths.APPEARANCE, WearCodec.encode(WearAppearancePayload.serializer(), payload))
            }
            lastAppearance = payload
            appearanceRemoved = false
        }.onFailure { ConnLog.w(ConnLog.WEAR, "Appearance sync failed", it) }
    }

    // --- messages ------------------------------------------------------------------------------------

    private suspend fun tellWatch(ring: ActiveRing): Boolean =
        settings.current().watch.syncEnabled && ring.alarm.watch.mode != WatchRingMode.PHONE_ONLY

    /**
     * Alarm and occurrence of [ringId]: from the ring this bridge saw start, else from the rings the
     * engine holds (persisted, so this also works after the phone app restarted). The watch matches
     * a stop by ring id first, by alarm and occurrence for a ring it started itself; (0, 0) only
     * when neither knows the ring.
     */
    private suspend fun ringRef(ringId: String): RingRef {
        rings[ringId]?.let { return it }
        val engine = runCatching { engine() }.getOrNull() ?: return UNKNOWN_RING
        val ring = runCatching { engine.ring(ringId) }.getOrNull()
            ?: guarded(ConnLog.WEAR, "Reading rings", LOOKUP_TIMEOUT_MILLIS) { engine.observeRings().first() }?.firstOrNull { it.ringId == ringId }
            ?: return UNKNOWN_RING
        return RingRef(ring.sourceId, ring.occurrenceAt)
    }

    /** Sends to every reachable watch with the app, in parallel. Returns how many received it. */
    private suspend fun broadcast(path: String, data: ByteArray): Int {
        val targets = guarded(ConnLog.WEAR, "Finding watches", LOOKUP_TIMEOUT_MILLIS) { dataLayer.watchNodes() }
            ?.also { nodesState.value = it }
            ?: return 0
        if (targets.isEmpty()) return 0
        return coroutineScope {
            targets.map { node ->
                async { guarded(ConnLog.WEAR, "Message to the watch", SEND_TIMEOUT_MILLIS) { dataLayer.sendMessage(node.id, path, data) } != null }
            }.awaitAll().count { it }
        }
    }

    internal companion object {
        const val LOOKUP_TIMEOUT_MILLIS = 4_000L
        const val SEND_TIMEOUT_MILLIS = 4_000L
        const val PUSH_TIMEOUT_MILLIS = 6_000L
        private const val REPORT_BUFFER = 32
        private val UNKNOWN_RING = RingRef(0L, 0L)
    }
}
