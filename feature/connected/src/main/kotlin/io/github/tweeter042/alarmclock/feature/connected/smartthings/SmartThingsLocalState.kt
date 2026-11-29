package io.github.tweeter042.alarmclock.feature.connected.smartthings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.internal.isUserUnlockedSafe
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Non-secret SmartThings bookkeeping: when the token was saved, how the last calls went, the
 * pending OAuth `state`, and the last device/scene lists (names only) so pickers can show the
 * selection offline. Tokens and the client secret live in SecretStore, never here.
 */
internal data class SmartThingsLocal(
    val tokenSavedAt: Long? = null,
    val lastSuccessAt: Long? = null,
    val lastFailureKind: SmartThingsException.Kind? = null,
    val lastFailureAt: Long? = null,
    val pendingState: String? = null,
    val pendingStateAt: Long? = null,
    val cachedDevicesJson: String? = null,
    val cachedScenesJson: String? = null,
)

internal interface SmartThingsLocalStore {
    val state: StateFlow<SmartThingsLocal>
    fun update(transform: (SmartThingsLocal) -> SmartThingsLocal)
}

/** In-memory store (tests, and the fallback while the phone is locked after a reboot). */
internal class MemorySmartThingsLocalStore(initial: SmartThingsLocal = SmartThingsLocal()) : SmartThingsLocalStore {
    private val flow = MutableStateFlow(initial)
    override val state: StateFlow<SmartThingsLocal> = flow.asStateFlow()
    override fun update(transform: (SmartThingsLocal) -> SmartThingsLocal) = flow.update(transform)
}

/**
 * [SmartThingsLocalStore] in credential-encrypted SharedPreferences (`conn_smartthings`). Before
 * the first unlock the file cannot be opened: values then stay in memory until it can.
 */
internal class PrefsSmartThingsLocalStore(context: Context) : SmartThingsLocalStore {
    private val appContext = context.applicationContext ?: context
    private val flow = MutableStateFlow(SmartThingsLocal())
    private val lock = Any()

    @Volatile
    private var prefs: SharedPreferences? = null

    override val state: StateFlow<SmartThingsLocal>
        get() {
            open()
            return flow.asStateFlow()
        }

    override fun update(transform: (SmartThingsLocal) -> SmartThingsLocal) {
        val p = open()
        synchronized(lock) {
            val next = transform(flow.value)
            flow.value = next
            p?.edit { write(next) }
        }
    }

    private fun open(): SharedPreferences? {
        prefs?.let { return it }
        if (!appContext.isUserUnlockedSafe()) return null
        synchronized(lock) {
            prefs?.let { return it }
            val opened = try {
                appContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            } catch (e: IllegalStateException) {
                ConnLog.w(ConnLog.SMART_THINGS, "SmartThings state not readable yet", e)
                return null
            }
            prefs = opened
            // Values written while locked (in memory only) win over the file.
            flow.value = merge(read(opened), flow.value)
            return opened
        }
    }

    private fun read(p: SharedPreferences) = SmartThingsLocal(
        tokenSavedAt = p.long(KEY_TOKEN_SAVED_AT),
        lastSuccessAt = p.long(KEY_LAST_SUCCESS_AT),
        lastFailureKind = p.getString(KEY_LAST_FAILURE_KIND, null)?.let { name ->
            SmartThingsException.Kind.entries.firstOrNull { it.name == name }
        },
        lastFailureAt = p.long(KEY_LAST_FAILURE_AT),
        pendingState = p.getString(KEY_PENDING_STATE, null),
        pendingStateAt = p.long(KEY_PENDING_STATE_AT),
        cachedDevicesJson = p.getString(KEY_DEVICES, null),
        cachedScenesJson = p.getString(KEY_SCENES, null),
    )

    private fun merge(stored: SmartThingsLocal, memory: SmartThingsLocal) = SmartThingsLocal(
        tokenSavedAt = memory.tokenSavedAt ?: stored.tokenSavedAt,
        lastSuccessAt = memory.lastSuccessAt ?: stored.lastSuccessAt,
        lastFailureKind = memory.lastFailureKind ?: stored.lastFailureKind,
        lastFailureAt = memory.lastFailureAt ?: stored.lastFailureAt,
        pendingState = memory.pendingState ?: stored.pendingState,
        pendingStateAt = memory.pendingStateAt ?: stored.pendingStateAt,
        cachedDevicesJson = memory.cachedDevicesJson ?: stored.cachedDevicesJson,
        cachedScenesJson = memory.cachedScenesJson ?: stored.cachedScenesJson,
    )

    private fun SharedPreferences.Editor.write(s: SmartThingsLocal) {
        putLongOrRemove(KEY_TOKEN_SAVED_AT, s.tokenSavedAt)
        putLongOrRemove(KEY_LAST_SUCCESS_AT, s.lastSuccessAt)
        putString(KEY_LAST_FAILURE_KIND, s.lastFailureKind?.name)
        putLongOrRemove(KEY_LAST_FAILURE_AT, s.lastFailureAt)
        putString(KEY_PENDING_STATE, s.pendingState)
        putLongOrRemove(KEY_PENDING_STATE_AT, s.pendingStateAt)
        putString(KEY_DEVICES, s.cachedDevicesJson)
        putString(KEY_SCENES, s.cachedScenesJson)
    }

    private fun SharedPreferences.long(key: String): Long? = if (contains(key)) getLong(key, 0L) else null

    private fun SharedPreferences.Editor.putLongOrRemove(key: String, value: Long?) {
        if (value == null) remove(key) else putLong(key, value)
    }

    private companion object {
        const val FILE = "conn_smartthings"
        const val KEY_TOKEN_SAVED_AT = "token_saved_at"
        const val KEY_LAST_SUCCESS_AT = "last_success_at"
        const val KEY_LAST_FAILURE_KIND = "last_failure_kind"
        const val KEY_LAST_FAILURE_AT = "last_failure_at"
        const val KEY_PENDING_STATE = "pending_state"
        const val KEY_PENDING_STATE_AT = "pending_state_at"
        const val KEY_DEVICES = "cached_devices"
        const val KEY_SCENES = "cached_scenes"
    }
}
