package io.github.tweeter042.alarmclock.feature.sleep.calculator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

enum class CalculatorMode { SLEEP_NOW, WAKE_AT }

data class CalculatorUiState(
    val loaded: Boolean = false,
    /** `settings.bedtime.fallAsleepMinutes` (valid range). */
    val fallAsleepMinutes: Int = BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES,
    val goalMinutes: Int = BedtimeSettings().sleepGoalMinutes,
    /** Prefill of "Wake up at…": the next alarm's time, else 07:00. */
    val suggestedWake: AlarmTime = DEFAULT_WAKE,
    val bedtime: BedtimeSettings = BedtimeSettings(),
) {
    companion object {
        val DEFAULT_WAKE = AlarmTime(7, 0)
    }
}

/**
 * The wake-up calculator. The time to fall asleep is `settings.bedtime.fallAsleepMinutes` (backed
 * up with the settings); [migrateFallAsleep] moves the value older builds kept in their own
 * preferences into the settings ([FallAsleepMigration]) before it is shown or changed.
 */
class WakeCalculatorViewModel(
    private val settings: SettingsRepository,
    engine: AlarmEngine,
    migrateFallAsleep: suspend () -> Unit = {},
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    /** Completes once the old preference is in the settings (or failed: it is retried at the next start). */
    private val migrated: Deferred<Unit> = viewModelScope.async {
        try {
            migrateFallAsleep()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SleepTrace.e("Time to fall asleep not moved to the settings", e)
        }
    }

    val state: StateFlow<CalculatorUiState> = flow {
        migrated.await()
        emitAll(
            combine(
                settings.settings.catch { e -> if (e is CancellationException) throw e else emit(AppSettings()) },
                engine.nextAlarm,
            ) { s, next ->
                CalculatorUiState(
                    loaded = true,
                    fallAsleepMinutes = s.bedtime.validFallAsleepMinutes,
                    goalMinutes = s.bedtime.sleepGoalMinutes,
                    suggestedWake = next?.let { SleepCycles.timeOf(it.triggerAt, zone()) } ?: CalculatorUiState.DEFAULT_WAKE,
                    bedtime = s.bedtime,
                )
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalculatorUiState())

    /** Saves the time to fall asleep in the settings (clamped to [BedtimeSettings.FALL_ASLEEP_MINUTES_RANGE]). */
    fun setFallAsleepMinutes(minutes: Int) {
        val value = minutes.coerceIn(BedtimeSettings.FALL_ASLEEP_MINUTES_RANGE)
        viewModelScope.launch {
            // After the one-time move, so the old preference can never replace this choice.
            migrated.await()
            try {
                settings.update { it.copy(bedtime = it.bedtime.copy(fallAsleepMinutes = value)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SleepTrace.e("Time to fall asleep could not be saved", e)
            }
        }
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
