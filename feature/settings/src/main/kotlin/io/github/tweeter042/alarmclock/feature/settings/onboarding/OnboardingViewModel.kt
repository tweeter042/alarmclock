package io.github.tweeter042.alarmclock.feature.settings.onboarding

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class OnboardingUiState(
    val settings: AppSettings? = null,
    val isSamsung: Boolean = false,
    /** Health items of the permissions page (live status). */
    val permissions: List<HealthItem> = emptyList(),
    val checking: Boolean = false,
    val finishing: Boolean = false,
) {
    val steps: List<OnboardingStep> get() = OnboardingFlow.steps(isSamsung)
}

/** First-run onboarding: language, theme, permissions, Samsung protection, watch, done. */
class OnboardingViewModel(
    private val settings: SettingsRepository,
    private val checker: ReliabilityChecker,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val mutableState = MutableStateFlow(OnboardingUiState(isSamsung = runCatching { checker.isSamsungDevice() }.getOrDefault(false)))
    val state: StateFlow<OnboardingUiState> = mutableState.asStateFlow()

    private var checkJob: Job? = null

    /** When the last check started (declared before init, which starts the first one). */
    private var lastCheckAt = 0L

    init {
        viewModelScope.launch {
            settings.settings.catch { emit(AppSettings()) }.collect { s -> mutableState.update { it.copy(settings = s) } }
        }
        refreshPermissions()
    }

    /** Back on screen (e.g. from a settings page): re-check unless a check just started. */
    fun onResume() {
        if (clock() - lastCheckAt > RESUME_RECHECK_MILLIS) refreshPermissions()
    }

    /** Re-reads the permissions (on resume and after each "Allow"). */
    fun refreshPermissions() {
        lastCheckAt = clock()
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            mutableState.update { it.copy(checking = true) }
            val items = try {
                withTimeoutOrNull(CHECK_TIMEOUT_MILLIS) { checker.check() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AlarmClock/Settings", "Permission check failed (${e.javaClass.simpleName})")
                null
            }
            mutableState.update { current ->
                current.copy(checking = false, permissions = items?.let(OnboardingFlow::permissionItems) ?: current.permissions)
            }
        }
    }

    /** Mirrors the chosen language into the settings (Android keeps the per-app language). */
    fun mirrorLanguage(language: AppLanguage) {
        viewModelScope.launch { settings.update { it.copy(region = it.region.copy(language = language)) } }
    }

    fun selectTheme(themeId: ThemeId) {
        viewModelScope.launch { settings.update { it.copy(appearance = it.appearance.copy(themeId = themeId)) } }
    }

    /**
     * Ends onboarding. The app shell then makes the alarm list the start destination and clears
     * the back stack, so nothing has to navigate.
     */
    fun finish() {
        if (mutableState.value.finishing) return
        mutableState.update { it.copy(finishing = true) }
        viewModelScope.launch {
            try {
                settings.update { it.copy(onboardingCompleted = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AlarmClock/Settings", "Could not finish onboarding (${e.javaClass.simpleName})")
                mutableState.update { it.copy(finishing = false) }
            }
        }
    }

    private companion object {
        const val CHECK_TIMEOUT_MILLIS = 30_000L
        const val RESUME_RECHECK_MILLIS = 2_000L
    }
}
