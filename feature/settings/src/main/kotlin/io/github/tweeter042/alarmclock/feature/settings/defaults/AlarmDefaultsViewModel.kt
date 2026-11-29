package io.github.tweeter042.alarmclock.feature.settings.defaults

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The choices offered by the alarm-defaults screen (pure). */
object DefaultsOptions {
    val FADE_SECONDS = listOf(0, 10, 30, 60, 120, 300)
    val SNOOZE_MINUTES = listOf(1, 3, 5, 10, 15, 20, 30)

    /** 0 = unlimited. */
    val SNOOZE_MAX = listOf(0, 1, 2, 3, 5, 10)
    val RING_MINUTES = listOf(1, 3, 5, 10, 15, 20, 30)
    const val MIN_VOLUME = 10
    const val VOLUME_STEP = 5

    /** The option closest to [value] (stored values may come from older versions or backups). */
    fun nearest(options: List<Int>, value: Int): Int = options.minByOrNull { kotlin.math.abs(it - value) } ?: value

    /**
     * The defaults as a template: id, label and dates are never part of it, so a new alarm never
     * inherits them, and a template never deletes itself after use (`Alarm.deleteAfterDismiss`).
     */
    fun template(alarm: Alarm): Alarm =
        alarm.copy(id = 0L, label = "", skippedOccurrenceAt = null, createdAt = 0L, updatedAt = 0L, deleteAfterDismiss = false)
}

/** Settings › Alarm defaults: edits `settings.alarmDefaults`, the template of new alarms. */
class AlarmDefaultsViewModel(
    private val settings: SettingsRepository,
    private val engine: AlarmEngine,
) : ViewModel() {

    val defaults: StateFlow<Alarm?> = settings.settings
        .catch { emit(AppSettings()) }
        .map { it.alarmDefaults }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val testScheduled = MutableStateFlow<Boolean?>(null)

    /** true = a test ring was scheduled, false = it could not be; null = nothing to report. */
    val testResult: StateFlow<Boolean?> = testScheduled.asStateFlow()

    fun update(transform: (Alarm) -> Alarm) {
        viewModelScope.launch {
            settings.update { it.copy(alarmDefaults = DefaultsOptions.template(transform(it.alarmDefaults))) }
        }
    }

    /** Rings the defaults in a few seconds so the user hears and feels them. */
    fun test(label: String) {
        viewModelScope.launch {
            val ok = try {
                val alarm = settings.current().alarmDefaults.copy(id = 0L, label = label)
                engine.testRing(alarm, TEST_DELAY_SECONDS)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AlarmClock/Settings", "Test ring failed (${e.javaClass.simpleName})")
                false
            }
            testScheduled.value = ok
        }
    }

    fun consumeTestResult() {
        testScheduled.value = null
    }

    private companion object {
        const val TEST_DELAY_SECONDS = 5
    }
}
