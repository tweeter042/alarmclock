package io.github.tweeter042.alarmclock.feature.clock.bedside

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** The night clock's own choices: screen brightness and the red tint. */
@Immutable
data class BedsidePrefs(
    val brightness: Float = BedsideMath.DEFAULT_BRIGHTNESS,
    val redTint: Boolean = false,
)

/** Remembers [BedsidePrefs] between nights. */
interface BedsidePreferences {
    val prefs: StateFlow<BedsidePrefs>

    /** Reads the stored values (off the main thread). */
    suspend fun load()

    fun setBrightness(value: Float)

    fun setRedTint(enabled: Boolean)
}

/**
 * [BedsidePreferences] in a small preferences file in device-protected storage (the night clock
 * may be the first thing opened after a reboot). Not part of backups: it is a device setting.
 */
class DeviceBedsidePreferences(context: Context) : BedsidePreferences {
    private val storage: Context = context.applicationContext.createDeviceProtectedStorageContext()
    private val state = MutableStateFlow(BedsidePrefs())
    @Volatile
    private var file: SharedPreferences? = null
    override val prefs: StateFlow<BedsidePrefs> = state.asStateFlow()

    override suspend fun load() {
        val values = withContext(Dispatchers.IO) {
            try {
                val f = storage.getSharedPreferences(FILE, Context.MODE_PRIVATE).also { file = it }
                BedsidePrefs(
                    brightness = BedsideMath.clampBrightness(f.getFloat(KEY_BRIGHTNESS, BedsideMath.DEFAULT_BRIGHTNESS)),
                    redTint = f.getBoolean(KEY_RED_TINT, false),
                )
            } catch (e: Exception) {
                Log.w(TAG, "Night clock settings unreadable (${e.javaClass.simpleName})")
                null
            }
        }
        if (values != null) state.value = values
    }

    override fun setBrightness(value: Float) {
        val v = BedsideMath.clampBrightness(value)
        state.update { it.copy(brightness = v) }
        file?.edit { putFloat(KEY_BRIGHTNESS, v) }
    }

    override fun setRedTint(enabled: Boolean) {
        state.update { it.copy(redTint = enabled) }
        file?.edit { putBoolean(KEY_RED_TINT, enabled) }
    }

    private companion object {
        const val FILE = "clock_bedside"
        const val KEY_BRIGHTNESS = "brightness"
        const val KEY_RED_TINT = "red_tint"
        const val TAG = "AlarmClock/Bedside"
    }
}

/** In-memory [BedsidePreferences] (tests, previews). */
class InMemoryBedsidePreferences(initial: BedsidePrefs = BedsidePrefs()) : BedsidePreferences {
    private val state = MutableStateFlow(initial)
    override val prefs: StateFlow<BedsidePrefs> = state.asStateFlow()
    override suspend fun load() = Unit
    override fun setBrightness(value: Float) = state.update { it.copy(brightness = BedsideMath.clampBrightness(value)) }
    override fun setRedTint(enabled: Boolean) = state.update { it.copy(redTint = enabled) }
}
