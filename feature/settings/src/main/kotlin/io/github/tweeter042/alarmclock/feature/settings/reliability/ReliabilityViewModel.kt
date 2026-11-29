package io.github.tweeter042.alarmclock.feature.settings.reliability

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.core.model.engine.ReliabilityChecker
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.ReliabilitySettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What "Repair now" found. */
enum class RepairResult { NOTHING_MISSING, REPAIRED, FAILED }

data class ReliabilityUiState(
    val loading: Boolean = true,
    val items: List<HealthItem> = emptyList(),
    val summary: HealthSummary = HealthSummary.Unknown,
    /** When the last check finished (epoch millis). */
    val checkedAt: Long? = null,
    val isSamsung: Boolean = false,
    val integrity: IntegrityReport? = null,
    val repairing: Boolean = false,
    val repairResult: RepairResult? = null,
    val test: TestAlarmState = TestAlarmState.Idle,
    /** The test alarm could not be scheduled. */
    val testError: Boolean = false,
    val reliability: ReliabilitySettings = ReliabilitySettings(),
) {
    /** The list shown on screen: problems first, items that do not apply left out. */
    val ordered: List<HealthItem> get() = HealthScore.ordered(items)
    fun item(id: HealthItemId): HealthItem? = items.firstOrNull { it.id == id }
}

/**
 * The health check: runs [ReliabilityChecker.check], keeps the score, the integrity report, the
 * test alarm and the reliability settings. Used by the health check, the Samsung wizard and
 * onboarding.
 */
class ReliabilityViewModel(
    private val checker: ReliabilityChecker,
    private val engine: AlarmEngine,
    private val settings: SettingsRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val loadIntegrity: Boolean = true,
) : ViewModel() {

    private val mutableState = MutableStateFlow(ReliabilityUiState(isSamsung = runCatching { checker.isSamsungDevice() }.getOrDefault(false)))
    val state: StateFlow<ReliabilityUiState> = mutableState.asStateFlow()

    private var refreshJob: Job? = null
    private var testJob: Job? = null

    /** When the last check started (declared before init, which starts the first one). */
    private var lastRefreshAt = 0L

    init {
        viewModelScope.launch {
            settings.settings
                .catch { emit(AppSettings()) }
                .collect { s -> mutableState.update { it.copy(reliability = s.reliability) } }
        }
        refresh()
        if (loadIntegrity) loadIntegrity()
    }

    /** Runs the health check again (on open, on resume, after a fix). */
    fun refresh() {
        refreshJob?.cancel()
        lastRefreshAt = clock()
        refreshJob = viewModelScope.launch {
            mutableState.update { it.copy(loading = true) }
            val items = try {
                withTimeoutOrNull(CHECK_TIMEOUT_MILLIS) { checker.check() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Health check failed (${e.javaClass.simpleName})")
                null
            }
            mutableState.update { current ->
                val list = items ?: current.items
                current.copy(loading = false, items = list, summary = HealthScore.of(list), checkedAt = if (items != null) clock() else current.checkedAt)
            }
        }
    }

    /** The screen came back to the foreground: re-check, and ask about a test that should have rung. */
    fun onResume() {
        // The first resume follows the check started in init.
        if (clock() - lastRefreshAt > RESUME_RECHECK_MILLIS) refresh()
        mutableState.update { it.copy(test = TestAlarmFlow.onTick(it.test, clock())) }
    }

    private fun loadIntegrity() {
        viewModelScope.launch {
            val report = integrity(repair = false)
            if (report != null) mutableState.update { it.copy(integrity = report) }
        }
    }

    /** "Repair now": re-registers every expected trigger that Android does not have. */
    fun repair() {
        if (mutableState.value.repairing) return
        mutableState.update { it.copy(repairing = true, repairResult = null) }
        viewModelScope.launch {
            val report = integrity(repair = true)
            mutableState.update {
                it.copy(
                    repairing = false,
                    integrity = report ?: it.integrity,
                    repairResult = when {
                        report == null -> RepairResult.FAILED
                        report.repaired -> RepairResult.REPAIRED
                        else -> RepairResult.NOTHING_MISSING
                    },
                )
            }
            refresh()
        }
    }

    fun consumeRepairResult() = mutableState.update { it.copy(repairResult = null) }

    private suspend fun integrity(repair: Boolean): IntegrityReport? = try {
        withTimeoutOrNull(INTEGRITY_TIMEOUT_MILLIS) { engine.integrityReport(repair) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Integrity check failed (${e.javaClass.simpleName})")
        null
    }

    /** "I've done this" (or undo) for a Samsung setting the app cannot read. */
    fun setManualConfirmed(id: HealthItemId, confirmed: Boolean) {
        mutableState.update { current ->
            val items = current.items.map { item ->
                if (item.id == id && (item.status == HealthStatus.MANUAL_CONFIRMED || item.status == HealthStatus.MANUAL_UNCONFIRMED)) {
                    item.copy(status = if (confirmed) HealthStatus.MANUAL_CONFIRMED else HealthStatus.MANUAL_UNCONFIRMED)
                } else {
                    item
                }
            }
            current.copy(items = items, summary = HealthScore.of(items))
        }
        viewModelScope.launch {
            try {
                checker.setManualConfirmed(id, confirmed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not store the confirmation (${e.javaClass.simpleName})")
            }
            refresh()
        }
    }

    // --- test alarm ------------------------------------------------------------------------

    /** Rings a test alarm in [TestAlarmFlow.DELAY_SECONDS] s with the alarm defaults' sound. */
    fun startTest(label: String) {
        val current = mutableState.value.test
        if (current is TestAlarmState.Scheduled || current is TestAlarmState.Ringing) return
        viewModelScope.launch {
            try {
                val defaults = settings.current().alarmDefaults
                engine.testRing(TestAlarmFlow.testAlarm(defaults, label), TestAlarmFlow.DELAY_SECONDS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Test alarm could not be scheduled (${e.javaClass.simpleName})")
                mutableState.update { it.copy(testError = true) }
                return@launch
            }
            mutableState.update { it.copy(test = TestAlarmFlow.start(clock()), testError = false) }
            watchTest()
        }
    }

    private fun watchTest() {
        testJob?.cancel()
        testJob = viewModelScope.launch {
            launch {
                engine.activeRing.collect { ring ->
                    mutableState.update { it.copy(test = TestAlarmFlow.onActiveRing(it.test, ring)) }
                    if (!mutableState.value.test.inProgress()) testJob?.cancel()
                }
            }
            launch {
                while (mutableState.value.test.inProgress()) {
                    delay(TICK_MILLIS)
                    mutableState.update { it.copy(test = TestAlarmFlow.onTick(it.test, clock())) }
                }
                testJob?.cancel()
            }
        }
    }

    /** The answer to "Did it ring?". */
    fun answerTest(rang: Boolean) {
        testJob?.cancel()
        mutableState.update { it.copy(test = TestAlarmState.Idle) }
        viewModelScope.launch {
            val now = clock()
            settings.update { it.copy(reliability = it.reliability.copy(lastTestOk = rang, lastTestAt = now)) }
            refresh()
        }
    }

    fun cancelTest() {
        testJob?.cancel()
        mutableState.update { it.copy(test = TestAlarmFlow.cancel()) }
    }

    fun consumeTestError() = mutableState.update { it.copy(testError = false) }

    // --- settings --------------------------------------------------------------------------

    /** The engine starts or stops the guard when the setting changes; the check follows shortly after. */
    fun setGuardService(enabled: Boolean) = updateReliability(recheckAfterMillis = GUARD_RECHECK_MILLIS) { it.copy(guardServiceEnabled = enabled) }
    fun setUpcomingNotice(minutes: Int) = updateReliability { it.copy(upcomingNoticeMinutes = minutes.coerceAtLeast(0)) }
    fun setMissedAlarmNotice(enabled: Boolean) = updateReliability { it.copy(missedAlarmNotice = enabled) }
    fun setRebootGrace(minutes: Int) = updateReliability { it.copy(rebootGraceMinutes = minutes.coerceAtLeast(0)) }

    private fun updateReliability(recheckAfterMillis: Long? = null, transform: (ReliabilitySettings) -> ReliabilitySettings) {
        viewModelScope.launch {
            settings.update { it.copy(reliability = transform(it.reliability)) }
            if (recheckAfterMillis != null) {
                delay(recheckAfterMillis)
                refresh()
            }
        }
    }

    private fun TestAlarmState.inProgress(): Boolean = this is TestAlarmState.Scheduled || this is TestAlarmState.Ringing

    private companion object {
        const val TAG = "AlarmClock/Settings"
        const val CHECK_TIMEOUT_MILLIS = 45_000L
        const val INTEGRITY_TIMEOUT_MILLIS = 25_000L
        const val TICK_MILLIS = 5_000L
        const val GUARD_RECHECK_MILLIS = 1_500L
        const val RESUME_RECHECK_MILLIS = 2_000L
    }
}
