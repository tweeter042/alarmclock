package io.github.tweeter042.alarmclock.feature.sleep.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.SmartThingsRoute
import io.github.tweeter042.alarmclock.core.ui.picker.TimePickerSheet
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.connected.SmartThingsDevicePicker
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.SystemDndControl
import io.github.tweeter042.alarmclock.feature.sleep.calculator.SleepCycles
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace

/** Settings › Bedtime destination: the screen plus its time, goal and reminder sheets. */
@Composable
internal fun BedtimeSettingsDestination(navController: NavHostController) {
    val context = LocalContext.current
    val app = context.applicationContext
    val vm = appViewModel { graph -> BedtimeSettingsViewModel(graph.settings, graph.engine) { SystemDndControl(app).hasAccess() } }
    val state by vm.state.collectAsStateWithLifecycle()
    val f = rememberUiFormatters()
    val zone = rememberZone()
    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    var goalDraft by rememberSaveable { mutableIntStateOf(-1) }
    LifecycleResumeEffect(vm) {
        vm.refreshAccess()
        onPauseOrDispose { }
    }

    BedtimeSettingsScreen(
        state = state,
        actions = BedtimeActions(
            onBack = { navController.popBackStack() },
            onUpdate = vm::update,
            onEditTime = { sheet = Sheet.TIME },
            onEditGoal = {
                goalDraft = state.bedtime.sleepGoalMinutes
                sheet = Sheet.GOAL
            },
            onEditReminder = { sheet = Sheet.REMINDER },
            onOpenDndAccess = {
                try {
                    context.startActivity(SystemDndControl.accessSettingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: ActivityNotFoundException) {
                    SleepTrace.w("Do Not Disturb access settings not found", e)
                }
            },
        ),
        lightsPicker = {
            SmartThingsDevicePicker(
                selectedDeviceIds = state.bedtime.dimDeviceIds,
                requiredCapability = SWITCH_LEVEL,
                onChange = { ids -> vm.update { it.copy(dimDeviceIds = ids) } },
                onOpenSetup = { navController.navigate(SmartThingsRoute) { launchSingleTop = true } },
            )
        },
    )

    when (sheet) {
        Sheet.NONE -> Unit
        Sheet.TIME -> {
            val nextAlarm = state.nextAlarm
            val supportingFormat = stringResource(R.string.sleep_bedtime_time_supporting)
            TimePickerSheet(
                initialTime = state.bedtime.time,
                onConfirm = { time ->
                    sheet = Sheet.NONE
                    vm.update { it.copy(time = time) }
                },
                onDismiss = { sheet = Sheet.NONE },
                title = stringResource(R.string.sleep_bedtime_time),
                supportingText = nextAlarm?.let { next ->
                    { time: AlarmTime ->
                        val alarm = SleepCycles.timeOf(next.triggerAt, zone)
                        val minutes = Math.floorMod(alarm.minuteOfDay - time.minuteOfDay, 24 * 60)
                        if (minutes == 0) null else String.format(supportingFormat, f.duration.duration(minutes * 60_000L), f.time.time(alarm))
                    }
                },
            )
        }
        Sheet.GOAL -> AppBottomSheet(onDismissRequest = { sheet = Sheet.NONE }, title = stringResource(R.string.sleep_bedtime_goal)) {
            val minutes = if (goalDraft > 0) goalDraft else state.bedtime.sleepGoalMinutes
            GoalSheetContent(
                minutes = minutes.coerceIn(GOAL_MIN, GOAL_MAX),
                f = f,
                onChange = { goalDraft = it },
                onDone = {
                    val chosen = (if (goalDraft > 0) goalDraft else state.bedtime.sleepGoalMinutes).coerceIn(GOAL_MIN, GOAL_MAX)
                    vm.update { it.copy(sleepGoalMinutes = chosen) }
                    sheet = Sheet.NONE
                },
            )
        }
        Sheet.REMINDER -> AppBottomSheet(onDismissRequest = { sheet = Sheet.NONE }, title = stringResource(R.string.sleep_bedtime_reminder)) {
            ReminderSheetContent(selected = state.bedtime.reminderMinutesBefore, f = f) { minutes ->
                vm.update { it.copy(reminderMinutesBefore = minutes) }
                sheet = Sheet.NONE
            }
        }
    }
}

private enum class Sheet { NONE, TIME, GOAL, REMINDER }

/** SmartThings capability of dimmable lights. */
private const val SWITCH_LEVEL = "switchLevel"
