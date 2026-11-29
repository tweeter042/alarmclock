package io.github.tweeter042.alarmclock.feature.clock.bedside

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class BedsideUiState(
    val nextAlarm: NextAlarm? = null,
    /** The last cached weather (never fetched here: the night clock stays offline). */
    val weather: WeatherSnapshot? = null,
    val prefs: BedsidePrefs = BedsidePrefs(),
)

/** The night clock: next alarm, cached weather and the remembered brightness / red tint. */
class BedsideViewModel(
    engine: AlarmEngine,
    weather: WeatherProvider,
    private val preferences: BedsidePreferences,
) : ViewModel() {

    val state: StateFlow<BedsideUiState> = combine(
        engine.nextAlarm,
        weather.latest
            .onStart { emit(null) }
            .catch { e ->
                Log.w(TAG, "Cached weather unavailable (${e.javaClass.simpleName})")
                emit(null)
            },
        preferences.prefs,
    ) { next, snapshot, prefs -> BedsideUiState(next, snapshot, prefs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), BedsideUiState(prefs = preferences.prefs.value))

    init {
        viewModelScope.launch {
            try {
                preferences.load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Night clock settings could not be loaded", e)
            }
        }
    }

    fun setBrightness(value: Float) = preferences.setBrightness(value)

    fun setRedTint(enabled: Boolean) = preferences.setRedTint(enabled)

    private companion object {
        const val TAG = "AlarmClock/Bedside"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
