package io.github.tweeter042.alarmclock.feature.connected.ui.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.repository.AlarmRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.WatchSettings
import io.github.tweeter042.alarmclock.feature.connected.internal.catching
import io.github.tweeter042.alarmclock.feature.connected.wear.NoWatchException
import io.github.tweeter042.alarmclock.feature.connected.wear.WatchAccount
import io.github.tweeter042.alarmclock.feature.connected.wear.WatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class WatchUiState(
    val status: WatchStatus = WatchStatus(),
    val settings: WatchSettings = WatchSettings(),
    val syncing: Boolean = false,
    val testing: Boolean = false,
)

internal data class WatchNotice(val kind: Kind, val count: Int = 0) {
    enum class Kind { SYNCED, SYNCED_NO_WATCH, SYNC_FAILED, TEST_SENT, NO_WATCH, MODE_SAVED, MODE_APPLIED }
}

/** Settings › Integrations › Galaxy Watch. */
internal class WatchViewModel(
    private val account: WatchAccount,
    private val settings: SettingsRepository,
    private val alarms: AlarmRepository,
) : ViewModel() {

    private val mutableState = MutableStateFlow(WatchUiState(status = account.status.value))
    val state: StateFlow<WatchUiState> = mutableState.asStateFlow()

    private val noticeChannel = Channel<WatchNotice>(Channel.BUFFERED)
    val notices: Flow<WatchNotice> = noticeChannel.receiveAsFlow()

    init {
        viewModelScope.launch { account.status.collect { status -> mutableState.update { it.copy(status = status) } } }
        viewModelScope.launch {
            settings.settings
                .map { it.watch }
                .catch { e -> if (e is CancellationException) throw e }
                .collect { watch -> mutableState.update { it.copy(settings = watch) } }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { catching { account.refreshStatus() } }
    }

    fun setSyncEnabled(enabled: Boolean) = updateWatch { it.copy(syncEnabled = enabled) }

    fun setThemeFollowsPhone(enabled: Boolean) = updateWatch { it.copy(themeFollowsPhone = enabled) }

    /** New alarms ring this way; with [applyToExisting] every saved alarm too. */
    fun setDefaultMode(mode: WatchRingMode, applyToExisting: Boolean) {
        viewModelScope.launch {
            catching {
                settings.update { s ->
                    s.copy(
                        watch = s.watch.copy(defaultMode = mode),
                        alarmDefaults = s.alarmDefaults.copy(watch = s.alarmDefaults.watch.copy(mode = mode)),
                    )
                }
            }
            if (!applyToExisting) {
                noticeChannel.send(WatchNotice(WatchNotice.Kind.MODE_SAVED))
                return@launch
            }
            val changed = catching {
                val all = alarms.getAlarms().filter { it.watch.mode != mode }
                all.forEach { alarm -> alarms.update(alarm.id) { it.copy(watch = it.watch.copy(mode = mode)) } }
                all.size
            }.getOrDefault(0)
            noticeChannel.send(WatchNotice(WatchNotice.Kind.MODE_APPLIED, changed))
        }
    }

    fun syncNow() {
        if (mutableState.value.syncing) return
        mutableState.update { it.copy(syncing = true) }
        viewModelScope.launch {
            try {
                val result = account.syncNow()
                val count = result.getOrNull()
                noticeChannel.send(
                    when {
                        count == null -> WatchNotice(WatchNotice.Kind.SYNC_FAILED)
                        count == 0 -> WatchNotice(WatchNotice.Kind.SYNCED_NO_WATCH)
                        else -> WatchNotice(WatchNotice.Kind.SYNCED, count)
                    },
                )
                account.refreshStatus()
            } finally {
                mutableState.update { it.copy(syncing = false) }
            }
        }
    }

    fun testVibration(label: String) {
        if (mutableState.value.testing) return
        mutableState.update { it.copy(testing = true) }
        viewModelScope.launch {
            try {
                val result = account.testVibration(label)
                noticeChannel.send(
                    result.fold(
                        { WatchNotice(WatchNotice.Kind.TEST_SENT, it) },
                        { if (it is NoWatchException) WatchNotice(WatchNotice.Kind.NO_WATCH) else WatchNotice(WatchNotice.Kind.SYNC_FAILED) },
                    ),
                )
            } finally {
                mutableState.update { it.copy(testing = false) }
            }
        }
    }

    private fun updateWatch(transform: (WatchSettings) -> WatchSettings) {
        viewModelScope.launch { catching { settings.update { s -> s.copy(watch = transform(s.watch)) } } }
    }
}
