package io.github.tweeter042.alarmclock.feature.clock.timer

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.service.RemoteTimerAction
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.TopLevelActions
import io.github.tweeter042.alarmclock.core.ui.picker.DurationDigits
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.notification.ClockControllers
import kotlinx.coroutines.launch

/** The Timer tab destination: ViewModel, sheets, dialogs and snackbars around [TimerScreen]. */
@Composable
internal fun TimerDestination(navController: NavHostController) {
    val context = LocalContext.current.applicationContext
    val clock = LocalUiClock.current
    val vm = appViewModel { graph ->
        TimerViewModel(graph.timers, ClockControllers.timer(context, graph, clock::now), graph.wear.watchTimers(), graph.wear::sendWatchTimerAction)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var digits by rememberSaveable(stateSaver = DurationDigits.Saver) { mutableStateOf(DurationDigits()) }
    var showNewTimer by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<Long?>(null) }
    // Preset editor: null = closed, 0 = new preset, otherwise the preset's id.
    var editingPreset by rememberSaveable { mutableStateOf<Long?>(null) }
    var newPresetDigits by rememberSaveable(stateSaver = DurationDigits.Saver) { mutableStateOf(DurationDigits()) }

    val messages = TimerMessages(
        deleted = stringResource(R.string.clock_timer_deleted),
        presetDeleted = stringResource(R.string.clock_preset_deleted),
        failed = stringResource(R.string.clock_timer_error),
        undo = stringResource(R.string.clock_action_undo),
        watchUnreachable = stringResource(R.string.clock_timer_watch_unreachable),
    )
    val currentMessages by rememberUpdatedState(messages)

    fun show(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = message,
                actionLabel = undo?.let { currentMessages.undo },
                duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    LaunchedEffect(vm) {
        vm.eventFlow.collect { event ->
            val m = currentMessages
            when (event) {
                is TimerEvent.Deleted -> show(m.deleted) { vm.restore(event.timer) }
                is TimerEvent.PresetDeleted -> show(m.presetDeleted) { vm.restorePreset(event.preset) }
                TimerEvent.Failed -> show(m.failed)
                TimerEvent.WatchUnreachable -> show(m.watchUnreachable)
            }
        }
    }

    val actions = remember(vm) {
        TimerActions(
            onToggle = { vm.toggle(it.id) },
            onReset = { vm.reset(it.id) },
            onAddMinute = { vm.addMinute(it.id) },
            onDelete = { vm.delete(it.id) },
            onRename = { renaming = it.id },
            onStartNew = { duration ->
                vm.startNew(duration)
                digits = DurationDigits()
            },
            onStartPreset = vm::startPreset,
            onEditPreset = { editingPreset = it.id },
            onAddPreset = {
                newPresetDigits = digits
                editingPreset = 0L
            },
            onAddTimer = { showNewTimer = true },
        )
    }

    // The watch owns its timers: every button is a request to the watch (no rename, no undo).
    val watchActions = remember(vm) {
        TimerActions(
            onToggle = { vm.watchAction(it, if (it.state == TimerState.RUNNING) RemoteTimerAction.PAUSE else RemoteTimerAction.RESUME) },
            onReset = { vm.watchAction(it, RemoteTimerAction.RESET) },
            onStop = { vm.watchAction(it, RemoteTimerAction.STOP) },
            onAddMinute = { vm.watchAction(it, RemoteTimerAction.ADD_MINUTE) },
            onDelete = { vm.watchAction(it, RemoteTimerAction.DELETE) },
        )
    }

    TimerScreen(
        state = state,
        actions = actions,
        digits = digits,
        onDigitsChange = { digits = it },
        snackbarHostState = snackbar,
        topActions = { TopLevelActions(navController) },
        watchActions = watchActions,
    )

    if (showNewTimer) {
        NewTimerSheet(
            presets = state.presets,
            onDismiss = { showNewTimer = false },
            onStart = { vm.startNew(it) },
            onStartPreset = vm::startPreset,
            onEditPreset = { editingPreset = it.id },
            onAddPreset = {
                newPresetDigits = it
                editingPreset = 0L
            },
        )
    }

    val presetId = editingPreset
    if (presetId != null) {
        val preset = state.presets.firstOrNull { it.id == presetId }
        if (presetId == 0L || preset != null) {
            PresetEditorSheet(
                preset = preset,
                initial = newPresetDigits,
                onDismiss = { editingPreset = null },
                onSave = vm::savePreset,
                onDelete = vm::deletePreset,
            )
        } else if (state.loaded) {
            // The preset was deleted elsewhere while its editor was open.
            LaunchedEffect(presetId) { editingPreset = null }
        }
    }

    val renameId = renaming
    if (renameId != null) {
        val timer = state.timers.firstOrNull { it.id == renameId }
        if (timer != null) {
            RenameTimerDialog(timer, onDismiss = { renaming = null }, onRename = { vm.rename(timer.id, it) })
        } else if (state.loaded) {
            LaunchedEffect(renameId) { renaming = null }
        }
    }
}

private class TimerMessages(val deleted: String, val presetDeleted: String, val failed: String, val undo: String, val watchUnreachable: String)
