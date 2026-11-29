package io.github.tweeter042.alarmclock.feature.sleep.calculator

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmEditRoute
import io.github.tweeter042.alarmclock.feature.sleep.R
import kotlinx.coroutines.launch

/** Wake-up calculator destination: mode and wake-up time survive rotation; tapping a time sets an alarm or the bedtime. */
@Composable
internal fun WakeCalculatorDestination(navController: NavHostController) {
    val context = LocalContext.current.applicationContext
    val vm = appViewModel { graph ->
        val migration = FallAsleepMigration.create(context, graph.settings)
        WakeCalculatorViewModel(graph.settings, graph.engine, migrateFallAsleep = { migration.run() })
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val f = rememberUiFormatters()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var modeIndex by rememberSaveable { mutableIntStateOf(CalculatorMode.SLEEP_NOW.ordinal) }
    // -1 until the user picks a time: until then "Wake up at…" starts from the next alarm.
    var wakeMinute by rememberSaveable { mutableIntStateOf(-1) }
    var editFallAsleep by rememberSaveable { mutableStateOf(false) }
    val wakeTime = if (wakeMinute >= 0) AlarmTime.fromMinuteOfDay(wakeMinute) else state.suggestedWake
    val undo = stringResource(R.string.sleep_calc_undo)

    WakeCalculatorScreen(
        state = state,
        mode = CalculatorMode.entries[modeIndex],
        onModeChange = { modeIndex = it.ordinal },
        wakeTime = wakeTime,
        onWakeTimeChange = { wakeMinute = it.minuteOfDay },
        actions = CalculatorActions(
            onBack = { navController.popBackStack() },
            onSetAlarm = { time ->
                navController.navigate(AlarmEditRoute(presetHour = time.hour, presetMinute = time.minute)) { launchSingleTop = true }
            },
            onUseAsBedtime = { time ->
                vm.useAsBedtime(time) { previous ->
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar(
                            message = resources.getString(R.string.sleep_calc_bedtime_saved, f.time.time(time)),
                            actionLabel = undo,
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) vm.restoreBedtime(previous)
                    }
                }
            },
            onEditFallAsleep = { editFallAsleep = true },
        ),
        snackbarHostState = snackbar,
    )

    if (editFallAsleep) {
        AppBottomSheet(onDismissRequest = { editFallAsleep = false }, title = stringResource(R.string.sleep_calc_fall_asleep)) {
            FallAsleepSheetContent(selected = state.fallAsleepMinutes, f = f) { minutes ->
                vm.setFallAsleepMinutes(minutes)
                editFallAsleep = false
            }
        }
    }
}
