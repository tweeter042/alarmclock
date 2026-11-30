package io.github.tweeter042.alarmclock.feature.alarms.edit

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HandwritingModelsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HolidaysRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MissionAssetsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MissionPreviewRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SmartThingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WatchRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.rememberUnsavedWork
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.list.AlarmsResults
import io.github.tweeter042.alarmclock.feature.alarms.sound.AlarmSoundAccess
import kotlinx.coroutines.launch

/**
 * The editor destination: ViewModel, results for the list, snackbars and navigation. Its unsaved
 * changes are reported to the app shell ([rememberUnsavedWork], [entry] is its back stack entry):
 * a notification, widget or shortcut that would close the editor asks first.
 */
@Composable
internal fun AlarmEditorRoute(route: AlarmEditRoute, navController: NavHostController, entry: NavBackStackEntry) {
    val graph = LocalAppGraph.current
    val clock = LocalUiClock.current
    val context = LocalContext.current
    val vm: AlarmEditorViewModel = viewModel {
        val sounds = AlarmSoundAccess(context, graph)
        AlarmEditorViewModel(
            route, createSavedStateHandle(), graph.alarms, graph.engine, graph.settings, graph.holidayProvider, clock,
            onSoundsDropped = sounds::forget,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources by rememberUpdatedState(LocalResources.current)
    val exit = dropUnlessResumed { navController.popBackStack() }
    val unsaved = rememberUnsavedWork(entry, unsaved = (state as? EditorUiState.Ready)?.editor?.isDirty == true)

    LaunchedEffect(vm) {
        vm.eventFlow.collect { event ->
            when (event) {
                is EditorEvent.Saved -> {
                    navController.previousBackStackEntry?.savedStateHandle?.set(AlarmsResults.SAVED_NEXT_AT, event.nextAt ?: -1L)
                    navController.popBackStack()
                }
                is EditorEvent.Deleted -> {
                    navController.previousBackStackEntry?.savedStateHandle
                        ?.set(AlarmsResults.DELETED_ALARM, ModelJson.encodeToString(Alarm.serializer(), event.alarm))
                    navController.popBackStack()
                }
                else -> {
                    val message = when (event) {
                        EditorEvent.PreviewScheduled -> resources.getString(R.string.alarms_editor_preview_scheduled)
                        is EditorEvent.Blocked -> resources.getString(R.string.alarms_editor_blocked)
                        is EditorEvent.GroupCreated -> resources.getString(R.string.alarms_editor_group_created, event.group.name)
                        else -> resources.getString(R.string.alarms_snack_failed)
                    }
                    launch {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(message)
                    }
                }
            }
        }
    }

    when (val current = state) {
        EditorUiState.Loading -> EditorPlaceholder(isNew = route.alarmId <= 0, notFound = false, onBack = exit)
        EditorUiState.NotFound -> EditorPlaceholder(isNew = route.alarmId <= 0, notFound = true, onBack = exit)
        is EditorUiState.Ready -> AlarmEditorScreen(
            state = current,
            onAction = vm::onAction,
            callbacks = remember(vm, navController, exit) {
                EditorCallbacks(
                    onExit = exit,
                    onSave = vm::save,
                    onPreview = vm::preview,
                    onDelete = vm::delete,
                    onCreateGroup = vm::createGroup,
                    onManageHolidays = { navController.navigate(HolidaysRoute) },
                    onOpenWatchSetup = { navController.navigate(WatchRoute) },
                    onOpenSmartThingsSetup = { navController.navigate(SmartThingsRoute) },
                    onManageMissionAssets = { navController.navigate(MissionAssetsRoute) },
                    onTryMission = { mission ->
                        navController.navigate(MissionPreviewRoute(ModelJson.encodeToString(MissionConfig.serializer(), mission)))
                    },
                    onManageHandwriting = { navController.navigate(HandwritingModelsRoute) },
                )
            },
            snackbarHostState = snackbar,
            leaveRequested = unsaved.leaveRequested,
            onLeaveAnswer = { discard -> if (!unsaved.answer(discard) && discard) navController.popBackStack() },
        )
    }
}
