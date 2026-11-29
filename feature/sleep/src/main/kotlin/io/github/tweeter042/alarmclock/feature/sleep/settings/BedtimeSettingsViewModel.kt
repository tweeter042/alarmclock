package io.github.tweeter042.alarmclock.feature.sleep.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BedtimeUiState(
    val loaded: Boolean = false,
    val bedtime: BedtimeSettings = BedtimeSettings(),
    /** settings.reliability.lowBatteryPercent (threshold of the battery check). */
    val lowBatteryPercent: Int = 20,
    /** The user granted Do Not Disturb (notification policy) access. */
    val dndAccess: Boolean = false,
    val nextAlarm: NextAlarm? = null,
)

/** Settings › Bedtime: every change is saved at once (SleepServices reschedules the triggers). */
class BedtimeSettingsViewModel(
    private val settings: SettingsRepository,
    engine: AlarmEngine,
    private val dndAccess: () -> Boolean,
) : ViewModel() {
    private val access = MutableStateFlow(runCatching(dndAccess).getOrDefault(false))

    val state: StateFlow<BedtimeUiState> = combine(
        settings.settings.catch { e -> if (e is CancellationException) throw e else emit(AppSettings()) },
        access,
        engine.nextAlarm,
    ) { s, granted, next ->
        BedtimeUiState(
            loaded = true,
            bedtime = s.bedtime,
            lowBatteryPercent = s.reliability.lowBatteryPercent,
            dndAccess = granted,
            nextAlarm = next,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BedtimeUiState())

    /** Re-reads the Do Not Disturb access (the user may come back from the system settings). */
    fun refreshAccess() {
        access.value = runCatching(dndAccess).getOrDefault(false)
    }

    fun update(transform: (BedtimeSettings) -> BedtimeSettings) {
        viewModelScope.launch {
            try {
                settings.update { it.copy(bedtime = transform(it.bedtime)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SleepTrace.e("Bedtime settings could not be saved", e)
            }
        }
    }
}
