package io.github.tweeter042.alarmclock.feature.connected.smartthings

import io.github.tweeter042.alarmclock.core.model.repository.SecretStore
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.catching
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException.Kind
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsApi
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsAuth
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsEndpoints
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsJson
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsOAuth
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.StDevice
import io.github.tweeter042.alarmclock.feature.connected.sunrise.DimRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject

/** Everything the SmartThings screen shows about the connection. */
data class SmartThingsStatus(
    val enabled: Boolean = false,
    val mode: SmartThingsAuthMode = SmartThingsAuthMode.PERSONAL_TOKEN,
    val hasToken: Boolean = false,
    val hasRefreshToken: Boolean = false,
    val hasClientSecret: Boolean = false,
    val clientId: String = "",
    val redirectUri: String = "",
    /** When the current token was saved (personal token) or obtained (OAuth). */
    val tokenSavedAt: Long? = null,
    /** OAuth access token expiry (refreshed automatically). */
    val accessTokenExpiresAt: Long? = null,
    val lastSuccessAt: Long? = null,
    val lastFailureKind: Kind? = null,
    val lastFailureAt: Long? = null,
    /** A browser sign-in was started and its redirect has not arrived yet. */
    val signInPending: Boolean = false,
) {
    val connected: Boolean get() = enabled && hasToken

    /** The last call failed because of the credentials (more recent than the last success). */
    val credentialsRejected: Boolean
        get() = lastFailureKind != null && lastFailureKind.let {
            it == Kind.UNAUTHORIZED || it == Kind.AUTH_EXPIRED || it == Kind.FORBIDDEN
        } && (lastSuccessAt == null || (lastFailureAt ?: 0L) >= lastSuccessAt)

    /** The state the setup screen's status shows, in a word (`SmartHomeController.connection`). */
    val connection: SmartHomeConnection
        get() = when {
            connected && credentialsRejected -> SmartHomeConnection.SIGN_IN_AGAIN
            connected -> SmartHomeConnection.CONNECTED
            hasToken && !enabled -> SmartHomeConnection.PAUSED
            else -> SmartHomeConnection.NOT_SET_UP
        }
}

/**
 * The SmartThings setup used by the SmartThings screen (implemented by [SmartThingsController];
 * the screens reach it through `AppGraph.smartHome`).
 */
interface SmartThingsAccount {
    val status: Flow<SmartThingsStatus>

    /** Where personal access tokens are created (opened in the browser). */
    val tokensPageUrl: String

    /** Saves and checks a pasted personal access token. Returns the SmartThings location names. */
    suspend fun savePersonalToken(input: String): Result<List<String>>

    /** OAuth client of an "API Access" app registered with the SmartThings CLI. A null [clientSecret] keeps the stored one. */
    suspend fun saveOAuthClient(clientId: String, clientSecret: String?, redirectUri: String): Result<Unit>

    /** Starts a browser sign-in: returns the authorize URL (with a fresh `state`). */
    suspend fun beginAuthorization(): Result<String>

    /**
     * Finishes the sign-in with the redirect (deep link) or what the user pasted (the redirect URL
     * or just the code). [fromRedirect] requires the `state` of the pending sign-in.
     */
    suspend fun completeAuthorization(input: String, fromRedirect: Boolean = false): Result<List<String>>

    suspend fun setMode(mode: SmartThingsAuthMode)

    /** Pauses or resumes SmartThings for alarms without forgetting the credentials. */
    suspend fun setEnabled(enabled: Boolean)

    /** Calls the API (`GET /locations`). Returns the location names. */
    suspend fun check(): Result<List<String>>

    /** Forgets the tokens, the client secret and the cached lists. */
    suspend fun disconnect()

    suspend fun devices(forceRefresh: Boolean): Result<List<SmartDevice>>

    suspend fun scenes(forceRefresh: Boolean): Result<List<SmartScene>>

    /** Last known lists (also offline), or null. */
    fun cachedDevices(): List<SmartDevice>?

    fun cachedScenes(): List<SmartScene>?
}

/** Per-device outcome of a command. */
internal data class DeviceCommandResult(val deviceId: String, val error: Throwable?) {
    val ok: Boolean get() = error == null
}

/** A light as SmartThings reports it now: switched on or not, and how bright (null: not reported). */
internal data class LightReading(val on: Boolean?, val levelPercent: Int?) {
    /** The switch says on; a light that reports no switch counts as on while it has some brightness. */
    val isOn: Boolean get() = on ?: ((levelPercent ?: 0) > 0)
}

/**
 * SmartThings for the app: [SmartHomeController] (scenes and lights for alarms) plus
 * [SmartThingsAccount] (setup). Never throws: failures are [Result]s carrying a
 * [SmartThingsException]. The health of the connection (last success / failure) is recorded for
 * the setup screen.
 */
class SmartThingsController internal constructor(
    private val settings: SettingsRepository,
    private val secrets: SecretStore,
    private val local: SmartThingsLocalStore,
    private val api: SmartThingsApi,
    private val auth: SmartThingsAuth,
    private val endpoints: SmartThingsEndpoints,
    private val clock: () -> Long = System::currentTimeMillis,
) : SmartHomeController, SmartThingsAccount {

    /** The services this controller belongs to (lets this module's services find them). */
    @Volatile internal var owner: io.github.tweeter042.alarmclock.feature.connected.ConnectedServices? = null

    private val secretsChanged = MutableStateFlow(0)
    private val devicesLock = Mutex()
    private val scenesLock = Mutex()

    @Volatile private var devicesMemory: Cached<List<SmartDevice>>? = null

    @Volatile private var scenesMemory: Cached<List<SmartScene>>? = null

    /** Component layout of the devices seen in the last device list (for commands). */
    @Volatile private var deviceIndex: Map<String, StDevice> = emptyMap()

    private class Cached<T>(val at: Long, val value: T)

    // Lazy: building the flow reads the local state, which must not happen while the app graph is
    // being created (app start, possibly before the first unlock).
    override val status: Flow<SmartThingsStatus> by lazy {
        combine(settings.settings.map { it.smartThings }.distinctUntilChanged(), local.state, secretsChanged) { st, loc, _ -> st to loc }
            .mapLatest { (st, loc) ->
                SmartThingsStatus(
                    enabled = st.enabled,
                    mode = st.authMode,
                    hasToken = secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN) != null,
                    hasRefreshToken = secrets.get(SecretStore.SMARTTHINGS_REFRESH_TOKEN) != null,
                    hasClientSecret = secrets.get(SecretStore.SMARTTHINGS_CLIENT_SECRET) != null,
                    clientId = st.oauthClientId,
                    redirectUri = st.oauthRedirectUri,
                    tokenSavedAt = loc.tokenSavedAt,
                    accessTokenExpiresAt = st.accessTokenExpiresAt,
                    lastSuccessAt = loc.lastSuccessAt,
                    lastFailureKind = loc.lastFailureKind,
                    lastFailureAt = loc.lastFailureAt,
                    signInPending = loc.pendingState != null &&
                        (loc.pendingStateAt ?: 0L) + SmartThingsOAuth.STATE_MAX_AGE_MILLIS > clock(),
                )
            }
            .distinctUntilChanged()
    }

    override val isConfigured: Flow<Boolean> by lazy { status.map { it.connected }.distinctUntilChanged() }

    override val connection: Flow<SmartHomeConnection> by lazy { status.map { it.connection }.distinctUntilChanged() }

    override val tokensPageUrl: String get() = endpoints.tokensPage

    // --- SmartHomeController ---------------------------------------------------------------------

    override suspend fun testConnection(): Result<Unit> = check().map { }

    override suspend fun devices(): Result<List<SmartDevice>> = devices(forceRefresh = false)

    override suspend fun scenes(): Result<List<SmartScene>> = scenes(forceRefresh = false)

    override suspend fun runScene(sceneId: String): Result<Unit> = call { requireEnabled(); api.executeScene(sceneId) }

    override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> =
        commandAll(deviceIds) { device -> listOf(SmartThingsCommands.switch(on, device.component(SmartThingsCommands.SWITCH))) }

    override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> =
        commandAll(deviceIds) { device -> listOf(SmartThingsCommands.setLevel(percent, device.component(SmartThingsCommands.SWITCH_LEVEL))) }

    override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> =
        commandAll(deviceIds) { device ->
            listOf(SmartThingsCommands.setColorTemperature(kelvin, device.component(SmartThingsCommands.COLOR_TEMPERATURE)))
        }

    /** The bedtime dim of this module's [io.github.tweeter042.alarmclock.feature.connected.sunrise.LightDimmer] (a foreground service). */
    override suspend fun dimSlowly(deviceIds: List<String>, percent: Int, minutes: Int): Result<Unit> {
        val ids = deviceIds.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) return Result.success(Unit)
        val dimmer = owner?.dimmer ?: return Result.failure(SmartThingsException(Kind.NOT_CONFIGURED))
        return catching { dimmer.begin(DimRequest(ids, percent.coerceIn(1, 100), minutes.coerceIn(1, DimRequest.MAX_MINUTES))).getOrThrow() }
    }

    // --- SmartThingsAccount ----------------------------------------------------------------------

    override suspend fun savePersonalToken(input: String): Result<List<String>> {
        val token = SmartThingsOAuth.cleanPersonalToken(input) ?: return Result.failure(SmartThingsException(Kind.INVALID_INPUT))
        val previousToken = secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN)
        val previous = settings.current().smartThings
        val previousLocal = local.state.value
        val saved = catching {
            secrets.put(SecretStore.SMARTTHINGS_ACCESS_TOKEN, token)
            settings.update { s ->
                s.copy(smartThings = s.smartThings.copy(enabled = true, authMode = SmartThingsAuthMode.PERSONAL_TOKEN, accessTokenExpiresAt = null))
            }
        }
        secretsChanged.value++
        saved.exceptionOrNull()?.let { return Result.failure(it) }
        val checked = check()
        val rejected = (checked.exceptionOrNull() as? SmartThingsException)?.isAuthProblem == true
        if (rejected) {
            // A token SmartThings refuses is never kept: restore what was there before (if anything).
            catching {
                secrets.put(SecretStore.SMARTTHINGS_ACCESS_TOKEN, previousToken)
                settings.update { s ->
                    s.copy(
                        smartThings = s.smartThings.copy(
                            enabled = previous.enabled,
                            authMode = previous.authMode,
                            accessTokenExpiresAt = previous.accessTokenExpiresAt,
                        ),
                    )
                }
            }
            local.update { it.copy(tokenSavedAt = previousLocal.tokenSavedAt) }
        } else {
            // Saved (and working, or not checkable right now): the personal token replaces OAuth.
            catching { secrets.put(SecretStore.SMARTTHINGS_REFRESH_TOKEN, null) }
            local.update { it.copy(tokenSavedAt = clock()) }
            clearCaches()
        }
        secretsChanged.value++
        return checked
    }

    override suspend fun saveOAuthClient(clientId: String, clientSecret: String?, redirectUri: String): Result<Unit> = catching {
        val id = clientId.trim()
        val uri = redirectUri.trim()
        if (id.isEmpty() || !SmartThingsOAuth.isValidRedirectUri(uri)) throw SmartThingsException(Kind.MISSING_CLIENT)
        val secret = clientSecret?.trim()
        if (secret != null) {
            if (secret.isEmpty()) throw SmartThingsException(Kind.MISSING_CLIENT)
            secrets.put(SecretStore.SMARTTHINGS_CLIENT_SECRET, secret)
        } else if (secrets.get(SecretStore.SMARTTHINGS_CLIENT_SECRET) == null) {
            throw SmartThingsException(Kind.MISSING_CLIENT)
        }
        // The mode switches to OAuth only when a sign-in completes (a working token stays in use until then).
        settings.update { s -> s.copy(smartThings = s.smartThings.copy(oauthClientId = id, oauthRedirectUri = uri)) }
        secretsChanged.value++
    }

    override suspend fun beginAuthorization(): Result<String> = catching {
        val st = settings.current().smartThings
        if (st.oauthClientId.isBlank() || st.oauthRedirectUri.isBlank() || secrets.get(SecretStore.SMARTTHINGS_CLIENT_SECRET) == null) {
            throw SmartThingsException(Kind.MISSING_CLIENT)
        }
        val state = SmartThingsOAuth.newState()
        local.update { it.copy(pendingState = state, pendingStateAt = clock()) }
        SmartThingsOAuth.authorizeUrl(endpoints, st.oauthClientId.trim(), st.oauthRedirectUri.trim(), state)
    }

    override suspend fun completeAuthorization(input: String, fromRedirect: Boolean): Result<List<String>> {
        val parsed = SmartThingsOAuth.parseAuthorization(input) ?: return Result.failure(SmartThingsException(Kind.INVALID_INPUT))
        val pending = local.state.value
        val pendingValid = pending.pendingState != null && (pending.pendingStateAt ?: 0L) + SmartThingsOAuth.STATE_MAX_AGE_MILLIS > clock()
        // A redirect must answer our own pending sign-in; a pasted code without state is the user's call.
        val stateOk = when {
            parsed.state != null -> pendingValid && parsed.state == pending.pendingState
            else -> !fromRedirect
        }
        if (!stateOk) return Result.failure(SmartThingsException(Kind.STATE_MISMATCH))
        val exchanged = catching { auth.exchangeCode(parsed.code) }
        secretsChanged.value++
        exchanged.exceptionOrNull()?.let { return Result.failure(it) }
        local.update { it.copy(pendingState = null, pendingStateAt = null, tokenSavedAt = clock(), lastFailureKind = null, lastFailureAt = null) }
        clearCaches()
        return check()
    }

    override suspend fun setMode(mode: SmartThingsAuthMode) {
        catching { settings.update { s -> s.copy(smartThings = s.smartThings.copy(authMode = mode)) } }
    }

    override suspend fun setEnabled(enabled: Boolean) {
        catching { settings.update { s -> s.copy(smartThings = s.smartThings.copy(enabled = enabled)) } }
    }

    override suspend fun check(): Result<List<String>> = call {
        api.locations().mapNotNull { it.name?.takeIf(String::isNotBlank) }
    }

    override suspend fun disconnect() {
        catching {
            secrets.put(SecretStore.SMARTTHINGS_ACCESS_TOKEN, null)
            secrets.put(SecretStore.SMARTTHINGS_REFRESH_TOKEN, null)
            secrets.put(SecretStore.SMARTTHINGS_CLIENT_SECRET, null)
        }
        catching {
            settings.update { s -> s.copy(smartThings = s.smartThings.copy(enabled = false, accessTokenExpiresAt = null, locationId = null)) }
        }
        local.update { SmartThingsLocal() }
        clearCaches()
        secretsChanged.value++
        ConnLog.i(ConnLog.SMART_THINGS, "Disconnected")
    }

    override suspend fun devices(forceRefresh: Boolean): Result<List<SmartDevice>> = devicesLock.withLock {
        val memory = devicesMemory
        if (!forceRefresh && memory != null && clock() - memory.at < CACHE_MILLIS) return@withLock Result.success(memory.value)
        call {
            requireEnabled()
            val raw = api.devices()
            // Room names are a nicety: a token without location access still lists devices.
            val rooms = catching { api.locations().flatMap { location -> api.rooms(location.locationId) } }.getOrDefault(emptyList())
            deviceIndex = raw.associateBy { it.deviceId }
            SmartThingsJson.toSmartDevices(raw, SmartThingsJson.roomNames(rooms))
        }.onSuccess { list ->
            devicesMemory = Cached(clock(), list)
            local.update { it.copy(cachedDevicesJson = encode(list, SmartDevice.serializer())) }
        }
    }

    override suspend fun scenes(forceRefresh: Boolean): Result<List<SmartScene>> = scenesLock.withLock {
        val memory = scenesMemory
        if (!forceRefresh && memory != null && clock() - memory.at < CACHE_MILLIS) return@withLock Result.success(memory.value)
        call {
            requireEnabled()
            SmartThingsJson.toSmartScenes(api.scenes())
        }.onSuccess { list ->
            scenesMemory = Cached(clock(), list)
            local.update { it.copy(cachedScenesJson = encode(list, SmartScene.serializer())) }
        }
    }

    override fun cachedDevices(): List<SmartDevice>? =
        devicesMemory?.value ?: local.state.value.cachedDevicesJson?.let { decode(it, SmartDevice.serializer()) }

    override fun cachedScenes(): List<SmartScene>? =
        scenesMemory?.value ?: local.state.value.cachedScenesJson?.let { decode(it, SmartScene.serializer()) }

    // --- internal API (sunrise lights, hooks) ----------------------------------------------------

    /** True if SmartThings is switched on and a token is stored. */
    internal suspend fun isReady(): Boolean =
        settings.current().smartThings.enabled && secrets.get(SecretStore.SMARTTHINGS_ACCESS_TOKEN) != null

    /** Capabilities of [deviceIds] (from the device list, loaded if needed); unknown devices are absent. */
    internal suspend fun capabilitiesOf(deviceIds: Collection<String>): Map<String, Set<String>> {
        // Unknown ids: load the list (again, if a cached list does not have them).
        if (deviceIds.any { it !in deviceIndex }) devices(forceRefresh = devicesMemory != null)
        return deviceIds.mapNotNull { id -> deviceIndex[id]?.let { id to it.capabilityIds } }.toMap()
    }

    /**
     * Whether each light is on and how bright, now (`GET /devices/{id}/status`, in parallel), read
     * from the components that offer the switch and the level. A light that could not be read
     * maps to its failure.
     */
    internal suspend fun lightReadings(deviceIds: List<String>): Map<String, Result<LightReading>> {
        val ids = deviceIds.distinct()
        if (ids.isEmpty()) return emptyMap()
        if (!isReady()) return ids.associateWith { Result.failure(SmartThingsException(Kind.NOT_CONFIGURED)) }
        return coroutineScope {
            ids.map { id ->
                async {
                    val target = DeviceTarget(id, deviceIndex[id])
                    id to call {
                        SmartThingsJson.lightReading(
                            api.deviceStatus(id),
                            switchComponent = target.component(SmartThingsCommands.SWITCH),
                            levelComponent = target.component(SmartThingsCommands.SWITCH_LEVEL),
                        )
                    }
                }
            }.awaitAll().toMap()
        }
    }

    /** Sends commands built per device (in parallel). */
    internal suspend fun command(deviceIds: List<String>, build: (DeviceTarget) -> List<JsonObject>): List<DeviceCommandResult> {
        val ids = deviceIds.distinct()
        if (ids.isEmpty()) return emptyList()
        if (!isReady()) return ids.map { DeviceCommandResult(it, SmartThingsException(Kind.NOT_CONFIGURED)) }
        return coroutineScope {
            ids.map { id ->
                async {
                    val target = DeviceTarget(id, deviceIndex[id])
                    val commands = build(target)
                    if (commands.isEmpty()) {
                        DeviceCommandResult(id, null)
                    } else {
                        DeviceCommandResult(id, call { api.sendCommands(id, commands) }.exceptionOrNull())
                    }
                }
            }.awaitAll()
        }
    }

    /** A device a command is built for; [info] is null when the device list is not known. */
    internal class DeviceTarget(val id: String, val info: StDevice?) {
        fun component(capability: String): String = info?.componentFor(capability) ?: StDevice.MAIN
        fun supports(capability: String): Boolean? = info?.capabilityIds?.contains(capability)
    }

    // --- helpers ---------------------------------------------------------------------------------

    private suspend fun commandAll(deviceIds: List<String>, build: (DeviceTarget) -> List<JsonObject>): Result<Unit> {
        val results = command(deviceIds, build)
        val failure = results.firstOrNull { !it.ok }?.error
        return if (failure == null) Result.success(Unit) else Result.failure(failure)
    }

    private suspend fun requireEnabled() {
        if (!settings.current().smartThings.enabled) throw SmartThingsException(Kind.NOT_CONFIGURED)
    }

    /** Runs an API call and records the connection health. */
    private suspend fun <T> call(block: suspend () -> T): Result<T> {
        val result = catching(block)
        val now = clock()
        val error = result.exceptionOrNull()
        when {
            error == null -> {
                val loc = local.state.value
                if (loc.lastFailureKind != null || (loc.lastSuccessAt ?: 0L) < now - SUCCESS_WRITE_INTERVAL_MILLIS) {
                    local.update { it.copy(lastSuccessAt = now, lastFailureKind = null, lastFailureAt = null) }
                }
            }
            error.smartThingsKind() != Kind.NOT_CONFIGURED -> {
                ConnLog.w(ConnLog.SMART_THINGS, "SmartThings call failed: ${error.smartThingsKind()}")
                local.update { it.copy(lastFailureKind = error.smartThingsKind(), lastFailureAt = now) }
            }
        }
        return result
    }

    private fun clearCaches() {
        devicesMemory = null
        scenesMemory = null
        deviceIndex = emptyMap()
        local.update { it.copy(cachedDevicesJson = null, cachedScenesJson = null) }
    }

    private fun <T> encode(list: List<T>, serializer: kotlinx.serialization.KSerializer<T>): String =
        SmartThingsJson.json.encodeToString(ListSerializer(serializer), list)

    private fun <T> decode(json: String, serializer: kotlinx.serialization.KSerializer<T>): List<T>? =
        runCatching { SmartThingsJson.json.decodeFromString(ListSerializer(serializer), json) }.getOrNull()

    internal companion object {
        /** Device and scene lists are reused this long. */
        const val CACHE_MILLIS: Long = 5 * 60_000L
        private const val SUCCESS_WRITE_INTERVAL_MILLIS: Long = 60_000L
    }
}
