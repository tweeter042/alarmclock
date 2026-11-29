package io.github.tweeter042.alarmclock.feature.sleep.calculator

import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

/** The calculator's own preference (the time it takes to fall asleep); not part of the app settings. */
interface CalculatorPreferences {
    fun fallAsleepMinutes(): Int
    fun setFallAsleepMinutes(minutes: Int)
}

class PrefsCalculatorPreferences(context: Context) : CalculatorPreferences {
    private val prefs by lazy { (context.applicationContext ?: context).getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override fun fallAsleepMinutes(): Int =
        runCatching { prefs.getInt(KEY_FALL_ASLEEP, SleepCycles.DEFAULT_FALL_ASLEEP_MINUTES) }.getOrDefault(SleepCycles.DEFAULT_FALL_ASLEEP_MINUTES)

    override fun setFallAsleepMinutes(minutes: Int) {
        runCatching { prefs.edit { putInt(KEY_FALL_ASLEEP, minutes) } }
    }

    private companion object {
        const val FILE = "sleep_calculator"
        const val KEY_FALL_ASLEEP = "fall_asleep_minutes"
    }
}

enum class CalculatorMode { SLEEP_NOW, WAKE_AT }

data class CalculatorUiState(
    val loaded: Boolean = false,
    val fallAsleepMinutes: Int = SleepCycles.DEFAULT_FALL_ASLEEP_MINUTES,
    val goalMinutes: Int = BedtimeSettings().sleepGoalMinutes,
    /** Prefill of "Wake up at…": the next alarm's time, else 07:00. */
    val suggestedWake: AlarmTime = DEFAULT_WAKE,
    val bedtime: BedtimeSettings = BedtimeSettings(),
) {
    companion object {
        val DEFAULT_WAKE = AlarmTime(7, 0)
    }
}

class WakeCalculatorViewModel(
    private val settings: SettingsRepository,
    engine: AlarmEngine,
    private val preferences: CalculatorPreferences,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    private val fallAsleep = MutableStateFlow(preferences.fallAsleepMinutes().coerceIn(0, 120))

    val state: StateFlow<CalculatorUiState> = combine(
        settings.settings.catch { e -> if (e is CancellationException) throw e else emit(AppSettings()) },
        engine.nextAlarm,
        fallAsleep,
    ) { s, next, fall ->
        CalculatorUiState(
            loaded = true,
            fallAsleepMinutes = fall,
            goalMinutes = s.bedtime.sleepGoalMinutes,
            suggestedWake = next?.let { SleepCycles.timeOf(it.triggerAt, zone()) } ?: CalculatorUiState.DEFAULT_WAKE,
            bedtime = s.bedtime,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalculatorUiState())

    fun setFallAsleepMinutes(minutes: Int) {
        val value = minutes.coerceIn(0, 120)
        fallAsleep.value = value
        preferences.setFallAsleepMinutes(value)
    }

    /**
     * Makes [time] the bedtime (and switches the reminder on). Calls [onSaved] with the previous
     * bedtime settings so the change can be undone.
     */
    fun useAsBedtime(time: AlarmTime, onSaved: (previous: BedtimeSettings) -> Unit) {
        viewModelScope.launch {
            try {
                var previous: BedtimeSettings? = null
                settings.update { s ->
                    previous = s.bedtime
                    s.copy(bedtime = s.bedtime.copy(enabled = true, time = time, days = s.bedtime.days.ifEmpty { BedtimeSettings().days }))
                }
                previous?.let(onSaved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SleepTrace.e("Bedtime could not be saved", e)
            }
        }
    }

    fun restoreBedtime(previous: BedtimeSettings) {
        viewModelScope.launch {
            runCatching { settings.update { it.copy(bedtime = previous) } }.onFailure { SleepTrace.e("Bedtime could not be restored", it) }
        }
    }
}
