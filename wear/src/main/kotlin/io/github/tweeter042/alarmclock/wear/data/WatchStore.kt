package io.github.tweeter042.alarmclock.wear.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.wear.WatchLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** The watch's single state document (see [WatchState]). */
interface WatchStore {
    val state: Flow<WatchState>

    suspend fun current(): WatchState

    /** Atomically replaces the state with [transform] of it; returns the new state. */
    suspend fun update(transform: (WatchState) -> WatchState): WatchState
}

/**
 * [WatchStore] on Jetpack DataStore (JSON, kotlinx.serialization) in device-protected storage, so
 * alarms ring after a reboot before the first unlock. Corrupt files are replaced by the default
 * state (the phone re-sends its alarms on the next sync request).
 */
class DataStoreWatchStore(context: Context, scope: CoroutineScope) : WatchStore {

    private val dataStore: DataStore<WatchState> = DataStoreFactory.create(
        serializer = WatchStateSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler { error ->
            WatchLog.store.w("State file unreadable; starting fresh", error)
            WatchState()
        },
        scope = scope,
        produceFile = { file(context) },
    )

    override val state: Flow<WatchState> = dataStore.data

    override suspend fun current(): WatchState = dataStore.data.first()

    override suspend fun update(transform: (WatchState) -> WatchState): WatchState = dataStore.updateData { transform(it) }

    companion object {
        private const val FILE_NAME = "wear_state.json"

        fun file(context: Context): File {
            val deviceContext = context.createDeviceProtectedStorageContext()
            return File(File(deviceContext.filesDir, "datastore"), FILE_NAME)
        }
    }
}

/** JSON (de)serialization of [WatchState] with the shared [ModelJson] configuration. */
internal object WatchStateSerializer : Serializer<WatchState> {
    override val defaultValue: WatchState = WatchState()

    override suspend fun readFrom(input: InputStream): WatchState {
        val text = input.readBytes().decodeToString()
        if (text.isBlank()) return defaultValue
        return try {
            ModelJson.decodeFromString(WatchState.serializer(), text)
        } catch (e: SerializationException) {
            throw CorruptionException("Watch state is not valid JSON", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Watch state has invalid values", e)
        }
    }

    override suspend fun writeTo(t: WatchState, output: OutputStream) {
        output.write(ModelJson.encodeToString(WatchState.serializer(), t).encodeToByteArray())
    }
}

/** In-memory [WatchStore] (tests, previews). */
class MemoryWatchStore(initial: WatchState = WatchState()) : WatchStore {
    private val flow = MutableStateFlow(initial)
    private val lock = Mutex()

    override val state: Flow<WatchState> = flow.asStateFlow()

    val value: WatchState get() = flow.value

    override suspend fun current(): WatchState = flow.value

    override suspend fun update(transform: (WatchState) -> WatchState): WatchState = lock.withLock {
        transform(flow.value).also { flow.value = it }
    }
}
