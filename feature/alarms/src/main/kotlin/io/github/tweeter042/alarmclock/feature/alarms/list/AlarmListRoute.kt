package io.github.tweeter042.alarmclock.feature.alarms.list

import android.content.res.Resources
import android.util.Log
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AlarmScheduleCalculator
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.component.TopLevelActions
import io.github.tweeter042.alarmclock.core.ui.format.DurationRounding
import io.github.tweeter042.alarmclock.core.ui.format.DurationStyle
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmEditRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmGroupsRoute
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.core.ui.time.UiClock
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.AlarmListLogic
import io.github.tweeter042.alarmclock.feature.alarms.ui.dayAndTimeLabel
import io.github.tweeter042.alarmclock.feature.alarms.ui.rememberDayTimeLabel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Keys the editor uses to report back to the list (set on the list's back stack entry). */
internal object AlarmsResults {
    /** Long: the saved alarm's next ring (epoch millis), or -1 if it has no upcoming ring. */
    const val SAVED_NEXT_AT = "alarms.result.savedNextAt"

    /** String: the deleted alarm (ModelJson), so the list can offer "Undo". */
    const val DELETED_ALARM = "alarms.result.deletedAlarm"
}

/** The alarm list destination: ViewModel, sheets, snackbars and navigation around [AlarmListScreen]. */
@Composable
internal fun AlarmListRoute(navController: NavHostController, entry: NavBackStackEntry) {
    val graph = LocalAppGraph.current
    val clock = LocalUiClock.current
    val vm: AlarmListViewModel = viewModel {
        AlarmListViewModel(createSavedStateHandle(), graph.alarms, graph.engine, graph.holidayProvider, clock, graph.calendarRules.observe())
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val messages = rememberListMessages(clock)

    var actionsFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var showNap by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var showMove by rememberSaveable { mutableStateOf(false) }

    fun show(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = message,
                actionLabel = undo?.let { messages.value.undo },
                duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    LaunchedEffect(vm) {
        vm.eventFlow.collect { event ->
            val m = messages.value
            when (event) {
                is AlarmListEvent.Deleted -> show(m.deleted(event.alarms.size)) { vm.restore(event.alarms) }
                is AlarmListEvent.SkipSet -> show(m.skipSet(event.skippedAt)) { vm.clearSkip(event.alarm) }
                else -> show(m.of(event))
            }
        }
    }

    // Results of the editor.
    val handle = entry.savedStateHandle
    LaunchedEffect(handle) {
        handle.getStateFlow<Long?>(AlarmsResults.SAVED_NEXT_AT, null).collect { nextAt ->
            if (nextAt != null) {
                handle[AlarmsResults.SAVED_NEXT_AT] = null
                show(messages.value.saved(nextAt))
            }
        }
    }
    LaunchedEffect(handle) {
        handle.getStateFlow<String?>(AlarmsResults.DELETED_ALARM, null).collect { json ->
            if (json != null) {
                handle[AlarmsResults.DELETED_ALARM] = null
                val alarm = runCatching { ModelJson.decodeFromString(Alarm.serializer(), json) }
                    .onFailure { Log.w("AlarmClock/Alarms", "Unreadable deleted alarm", it) }
                    .getOrNull()
                if (alarm != null) show(messages.value.deleted(1)) { vm.restore(listOf(alarm)) }
            }
        }
    }

    val actions = remember(vm, navController) {
        AlarmListActions(
            onAdd = { navController.navigate(AlarmEditRoute()) },
            onOpen = { navController.navigate(AlarmEditRoute(alarmId = it.id)) },
            onToggle = vm::setEnabled,
            onStartSelection = vm::startSelection,
            onToggleSelected = vm::toggleSelected,
            onMore = { actionsFor = it.id },
            onDelete = vm::delete,
            onDuplicate = vm::duplicate,
            onToggleGroup = vm::setGroupEnabled,
            onToggleCollapsed = vm::toggleCollapsed,
            onExitSelection = vm::exitSelection,
            onToggleSelectAll = vm::toggleSelectAll,
            onBulkEnable = vm::setSelectedEnabled,
            onBulkDuplicate = vm::duplicateSelected,
            onBulkMove = { showMove = true },
            onBulkDelete = vm::deleteSelected,
            onNap = { showNap = true },
        )
    }

    AlarmListScreen(
        state = state,
        actions = actions,
        snackbarHostState = snackbar,
        topActions = {
            TopLevelActions(
                navController = navController,
                extraActions = {
                    AppIconButton(AppIcons.Nap, stringResource(R.string.alarms_action_nap), onClick = { showNap = true })
                    AppIconButton(AppIcons.Folder, stringResource(R.string.alarms_action_groups), onClick = { navController.navigate(AlarmGroupsRoute) })
                    AppIconButton(AppIcons.More, stringResource(R.string.alarms_action_more), onClick = { showMenu = true })
                },
            )
        },
    )

    val sheetAlarm = actionsFor?.let { id -> state.alarms.firstOrNull { it.id == id } }
    if (sheetAlarm != null) {
        val zone = rememberZone()
        val nextOccurrence = remember(sheetAlarm, state.groups, state.holidays) {
            AlarmScheduleCalculator.nextOccurrence(
                alarm = sheetAlarm.copy(skippedOccurrenceAt = null),
                after = Instant.ofEpochMilli(clock.now()).atZone(zone),
                isHoliday = { it in state.holidays },
                groupEnabled = !AlarmListLogic.silencedByGroup(sheetAlarm, state.groups),
            )?.toInstant()?.toEpochMilli()
        }
        AlarmActionsSheet(
            alarm = sheetAlarm,
            nextOccurrence = nextOccurrence,
            onDismiss = { actionsFor = null },
            onEdit = { navController.navigate(AlarmEditRoute(alarmId = sheetAlarm.id)) },
            onSkip = { vm.skipNext(sheetAlarm) },
            onUnskip = { vm.clearSkip(sheetAlarm) },
            onDuplicate = { vm.duplicate(sheetAlarm) },
            onTest = { vm.testRing(sheetAlarm) },
            onDelete = { vm.delete(sheetAlarm) },
        )
    }
    // The alarm disappeared (deleted elsewhere) while its sheet was open: forget the sheet.
    val sheetGone = actionsFor != null && sheetAlarm == null && state.loaded
    LaunchedEffect(sheetGone) { if (sheetGone) actionsFor = null }
    if (showNap) NapSheet(onDismiss = { showNap = false }, onStart = vm::startNap)
    if (showMenu) {
        AlarmListMenuSheet(
            onDismiss = { showMenu = false },
            onEnableAll = { vm.setAllEnabled(true) },
            onDisableAll = { vm.setAllEnabled(false) },
            onSelect = vm::enterSelectionMode,
            onGroups = { navController.navigate(AlarmGroupsRoute) },
        )
    }
    if (showMove) {
        MoveToGroupSheet(
            groups = state.groups,
            alarmCounts = remember(state.alarms) { state.alarms.mapNotNull { it.groupId }.groupingBy { it }.eachCount() },
            onDismiss = { showMove = false },
            onMove = vm::moveSelected,
            onCreate = vm::moveSelectedToNewGroup,
        )
    }
}

/** Snackbar texts, resolved with the current language, numerals and clock. */
internal class ListMessages(
    private val resources: Resources,
    private val formatters: UiFormatters,
    private val zone: ZoneId,
    private val clock: UiClock,
    private val dayTime: (String, String) -> String,
) {
    val undo: String get() = resources.getString(R.string.alarms_snack_undo)

    fun deleted(count: Int): String = number(resources.getQuantityString(R.plurals.alarms_snack_deleted, count, count))

    fun skipSet(at: Long): String = resources.getString(R.string.alarms_snack_skip_set, ringTime(at))

    fun saved(nextAt: Long): String {
        if (nextAt < 0) return resources.getString(R.string.alarms_snack_saved_silent)
        val remaining = nextAt - clock.now()
        return if (remaining < 60_000L) {
            resources.getString(R.string.alarms_snack_saved_soon)
        } else {
            resources.getString(R.string.alarms_snack_saved, formatters.duration.duration(remaining, DurationStyle.SHORT, DurationRounding.UP))
        }
    }

    fun of(event: AlarmListEvent): String = when (event) {
        is AlarmListEvent.Deleted -> deleted(event.alarms.size)
        is AlarmListEvent.SkipSet -> skipSet(event.skippedAt)
        is AlarmListEvent.Duplicated -> number(resources.getQuantityString(R.plurals.alarms_snack_duplicated, event.count, event.count))
        is AlarmListEvent.EnabledChanged -> when {
            event.count == 0 && event.enabled -> resources.getString(R.string.alarms_snack_all_on_already)
            event.count == 0 -> resources.getString(R.string.alarms_snack_all_off_already)
            event.enabled -> number(resources.getQuantityString(R.plurals.alarms_snack_turned_on, event.count, event.count))
            else -> number(resources.getQuantityString(R.plurals.alarms_snack_turned_off, event.count, event.count))
        }
        is AlarmListEvent.Moved -> if (event.groupName == null) {
            number(resources.getQuantityString(R.plurals.alarms_snack_moved_out, event.count, event.count))
        } else {
            // The group name is the user's text: only the count follows the numeral setting.
            resources.getQuantityString(R.plurals.alarms_snack_moved, event.count, formatters.time.number(event.count), event.groupName)
        }
        AlarmListEvent.SkipCleared -> resources.getString(R.string.alarms_snack_skip_cleared)
        AlarmListEvent.NothingToSkip -> resources.getString(R.string.alarms_snack_nothing_to_skip)
        is AlarmListEvent.NapStarted -> resources.getString(R.string.alarms_snack_nap, formatters.time.time(event.ringsAt, zone))
        AlarmListEvent.TestScheduled -> resources.getString(R.string.alarms_snack_test)
        AlarmListEvent.Failed -> resources.getString(R.string.alarms_snack_failed)
    }

    /** Digits of a count message in the user's numerals (no user text in these messages). */
    private fun number(text: String): String = formatters.time.localize(text)

    private fun ringTime(at: Long): String = dayAndTimeLabel(formatters, at, zone, clock.now(), dayTime)
}

@Composable
private fun rememberListMessages(clock: UiClock) = rememberUpdatedState(
    ListMessages(LocalResources.current, rememberUiFormatters(), rememberZone(), clock, rememberDayTimeLabel()),
)
