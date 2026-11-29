package io.github.tweeter042.alarmclock.feature.alarms.groups

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.ConfirmDialog
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.alarms.R
import io.github.tweeter042.alarmclock.feature.alarms.model.GroupOrdering
import kotlinx.coroutines.launch

/** Marks "create a new group" in the edit dialog state (real ids are > 0). */
private const val NEW_GROUP = -1L

/** The Groups destination. */
@Composable
internal fun AlarmGroupsRoute(navController: NavHostController) {
    val vm = appViewModel { graph -> AlarmGroupsViewModel(graph.alarms) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources by rememberUpdatedState(LocalResources.current)
    val back = dropUnlessResumed { navController.popBackStack() }

    // Edit dialog: which group (or NEW_GROUP), and the fields being edited.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var colorIndex by rememberSaveable { mutableIntStateOf(0) }
    var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(vm) {
        vm.eventFlow.collect { event ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                when (event) {
                    is GroupsEvent.Deleted -> {
                        val result = snackbar.showSnackbar(
                            message = resources.getString(R.string.alarms_groups_snack_deleted, event.group.name),
                            actionLabel = resources.getString(R.string.alarms_snack_undo),
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) vm.restore(event.group, event.alarmIds)
                    }
                    is GroupsEvent.Created -> snackbar.showSnackbar(resources.getString(R.string.alarms_groups_snack_created, event.group.name))
                    GroupsEvent.Failed -> snackbar.showSnackbar(resources.getString(R.string.alarms_snack_failed))
                }
            }
        }
    }

    AlarmGroupsScreen(
        state = state,
        actions = remember(vm, back) {
            GroupsActions(
                onBack = back,
                onCreate = {
                    editingId = NEW_GROUP
                    name = ""
                    colorIndex = GroupOrdering.nextColorIndex(vm.state.value.rows.map { it.group })
                },
                onEdit = { group ->
                    editingId = group.id
                    name = group.name
                    colorIndex = group.colorIndex.mod(GroupOrdering.COLOR_COUNT)
                },
                onDelete = { deletingId = it.id },
                onToggle = vm::setEnabled,
                onMove = vm::move,
            )
        },
        snackbarHostState = snackbar,
    )

    editingId?.let { id ->
        val existing = state.rows.firstOrNull { it.group.id == id }?.group
        GroupEditSheet(
            isNew = id == NEW_GROUP,
            name = name,
            colorIndex = colorIndex,
            onNameChange = { name = it },
            onColorChange = { colorIndex = it },
            onSave = { if (existing != null) vm.update(existing, name, colorIndex) else vm.create(name, colorIndex) },
            onDismiss = { editingId = null },
        )
    }
    deletingId?.let { id ->
        val row = state.rows.firstOrNull { it.group.id == id }
        if (row == null) {
            LaunchedEffect(id) { deletingId = null }
        } else {
            ConfirmDialog(
                title = stringResource(R.string.alarms_groups_delete_title, row.group.name),
                message = if (row.alarmCount == 0) {
                    stringResource(R.string.alarms_groups_delete_message_empty)
                } else {
                    rememberUiFormatters().time.localize(pluralStringResource(R.plurals.alarms_groups_delete_message, row.alarmCount, row.alarmCount))
                },
                confirmLabel = stringResource(R.string.alarms_groups_delete_confirm),
                onConfirm = { vm.delete(row.group) },
                onDismiss = { deletingId = null },
                destructive = true,
                icon = AppIcons.Delete,
            )
        }
    }
}
