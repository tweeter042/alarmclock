package io.github.tweeter042.alarmclock.feature.connected.ui.smartthings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsAccount
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsStatus
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A long-running action of the SmartThings screen (its button shows progress). */
internal enum class SmartThingsBusy { SAVING_TOKEN, SAVING_CLIENT, SIGNING_IN, CONNECTING, CHECKING, DISCONNECTING }

internal data class SmartThingsUiState(
    val loaded: Boolean = false,
    val status: SmartThingsStatus = SmartThingsStatus(),
    /** The tab the user looks at; null = the stored mode. */
    val modeShown: SmartThingsAuthMode? = null,
    val busy: SmartThingsBusy? = null,
    /** Result of the last check (save, sign-in or "Test connection"): the location names. */
    val check: Load<List<String>> = Load.Idle,
    val devices: Load<List<SmartDevice>> = Load.Idle,
    val scenes: Load<List<SmartScene>> = Load.Idle,
    /** Device and scene ids with a test command in flight. */
    val running: Set<String> = emptySet(),
) {
    val mode: SmartThingsAuthMode get() = modeShown ?: status.mode
}

/** One-off things the screen does: open the browser, show a snackbar. */
internal sealed interface SmartThingsEvent {
    data class OpenUrl(val url: String) : SmartThingsEvent
    data class Notice(val kind: Kind, val name: String? = null, val error: Throwable? = null) : SmartThingsEvent {
        enum class Kind { TOKEN_SAVED, TOKEN_SAVED_UNCHECKED, CLIENT_SAVED, CONNECTED, SCENE_RAN, DEVICE_DONE, FAILED, DISCONNECTED, NO_BROWSER }
    }
}

/** The SmartThings setup screen: connect (personal token or OAuth), test, browse, disconnect. */
internal class SmartThingsViewModel(
    private val account: SmartThingsAccount,
    private val home: SmartHomeController,
) : ViewModel() {

    private val mutableState = MutableStateFlow(SmartThingsUiState())
    val state: StateFlow<SmartThingsUiState> = mutableState.asStateFlow()

    private val eventChannel = Channel<SmartThingsEvent>(Channel.BUFFERED)
    val events: Flow<SmartThingsEvent> = eventChannel.receiveAsFlow()

    private var listsRequested = false

    init {
        viewModelScope.launch {
            account.status
                .catch { e -> if (e is CancellationException) throw e }
                .collect { status ->
                    val wasConnected = mutableState.value.status.connected
                    mutableState.update { it.copy(loaded = true, status = status) }
                    if (status.connected && (!wasConnected || !listsRequested)) loadLists(force = false)
                    if (!status.connected) mutableState.update { it.copy(devices = Load.Idle, scenes = Load.Idle) }
                }
        }
    }

    fun showMode(mode: SmartThingsAuthMode) = mutableState.update { it.copy(modeShown = mode) }

    fun saveToken(input: String) = busy(SmartThingsBusy.SAVING_TOKEN) {
        val result = account.savePersonalToken(input)
        mutableState.update { it.copy(check = result.toLoad()) }
        val error = result.exceptionOrNull()
        val st = error as? SmartThingsException
        when {
            error == null -> notice(SmartThingsEvent.Notice.Kind.TOKEN_SAVED)
            st != null && (st.isAuthProblem || st.kind == SmartThingsException.Kind.INVALID_INPUT) ->
                notice(SmartThingsEvent.Notice.Kind.FAILED, error = error)
            // Kept, but SmartThings could not be reached to check it.
            else -> notice(SmartThingsEvent.Notice.Kind.TOKEN_SAVED_UNCHECKED, error = error)
        }
        if (error == null) loadLists(force = true)
    }

    fun saveClient(clientId: String, clientSecret: String?, redirectUri: String) = busy(SmartThingsBusy.SAVING_CLIENT) {
        account.saveOAuthClient(clientId, clientSecret, redirectUri)
            .onSuccess { notice(SmartThingsEvent.Notice.Kind.CLIENT_SAVED) }
            .onFailure { notice(SmartThingsEvent.Notice.Kind.FAILED, error = it) }
    }

    /** Saves the client (if anything was typed) and opens the SmartThings sign-in page. */
    fun signIn(clientId: String, clientSecret: String?, redirectUri: String) = busy(SmartThingsBusy.SIGNING_IN) {
        val saved = account.saveOAuthClient(clientId, clientSecret, redirectUri)
        val error = saved.exceptionOrNull()
        if (error != null) {
            notice(SmartThingsEvent.Notice.Kind.FAILED, error = error)
            return@busy
        }
        account.beginAuthorization()
            .onSuccess { url -> eventChannel.send(SmartThingsEvent.OpenUrl(url)) }
            .onFailure { notice(SmartThingsEvent.Notice.Kind.FAILED, error = it) }
    }

    /** The redirect URL or code the user pasted. */
    fun completeSignIn(input: String) = busy(SmartThingsBusy.CONNECTING) {
        val result = account.completeAuthorization(input, fromRedirect = false)
        mutableState.update { it.copy(check = result.toLoad(), modeShown = null) }
        result
            .onSuccess { notice(SmartThingsEvent.Notice.Kind.CONNECTED) }
            .onFailure { notice(SmartThingsEvent.Notice.Kind.FAILED, error = it) }
        if (result.isSuccess) loadLists(force = true)
    }

    fun check() = busy(SmartThingsBusy.CHECKING) {
        mutableState.update { it.copy(check = Load.Loading) }
        val result = account.check()
        mutableState.update { it.copy(check = result.toLoad()) }
        if (result.isSuccess) loadLists(force = true)
    }

    fun showNoBrowser() {
        viewModelScope.launch { notice(SmartThingsEvent.Notice.Kind.NO_BROWSER) }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { account.setEnabled(enabled) }
    }

    fun refreshLists() = loadLists(force = true)

    fun testDevice(device: SmartDevice, on: Boolean) = running(device.id) {
        home.setSwitch(listOf(device.id), on)
            .onSuccess { notice(SmartThingsEvent.Notice.Kind.DEVICE_DONE, name = device.name) }
            .onFailure { notice(SmartThingsEvent.Notice.Kind.FAILED, error = it) }
    }

    fun runScene(scene: SmartScene) = running(scene.id) {
        home.runScene(scene.id)
            .onSuccess { notice(SmartThingsEvent.Notice.Kind.SCENE_RAN, name = scene.name) }
            .onFailure { notice(SmartThingsEvent.Notice.Kind.FAILED, error = it) }
    }

    fun disconnect() = busy(SmartThingsBusy.DISCONNECTING) {
        account.disconnect()
        mutableState.update { it.copy(check = Load.Idle, devices = Load.Idle, scenes = Load.Idle, modeShown = null) }
        notice(SmartThingsEvent.Notice.Kind.DISCONNECTED)
    }

    private fun loadLists(force: Boolean) {
        listsRequested = true
        viewModelScope.launch {
            mutableState.update { it.copy(devices = if (it.devices is Load.Ready) it.devices else Load.Loading) }
            val devices = account.devices(force)
            mutableState.update { it.copy(devices = devices.toLoad()) }
        }
        viewModelScope.launch {
            mutableState.update { it.copy(scenes = if (it.scenes is Load.Ready) it.scenes else Load.Loading) }
            val scenes = account.scenes(force)
            mutableState.update { it.copy(scenes = scenes.toLoad()) }
        }
    }

    private fun busy(kind: SmartThingsBusy, block: suspend () -> Unit) {
        if (mutableState.value.busy != null) return
        mutableState.update { it.copy(busy = kind) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                mutableState.update { it.copy(busy = null) }
            }
        }
    }

    private fun running(id: String, block: suspend () -> Unit) {
        if (id in mutableState.value.running) return
        mutableState.update { it.copy(running = it.running + id) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                mutableState.update { it.copy(running = it.running - id) }
            }
        }
    }

    private suspend fun notice(kind: SmartThingsEvent.Notice.Kind, name: String? = null, error: Throwable? = null) {
        eventChannel.send(SmartThingsEvent.Notice(kind, name, error))
    }

    private fun <T> Result<T>.toLoad(): Load<T> = fold({ Load.Ready(it) }, { Load.Failed(it) })
}
