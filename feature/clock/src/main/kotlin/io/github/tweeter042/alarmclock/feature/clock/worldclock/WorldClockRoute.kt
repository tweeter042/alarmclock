package io.github.tweeter042.alarmclock.feature.clock.worldclock

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.isThaiLocale
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.TopLevelActions
import io.github.tweeter042.alarmclock.core.ui.navigation.BedsideClockRoute
import io.github.tweeter042.alarmclock.feature.clock.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The World clock tab destination: ViewModel, sheets, reorder mode and the undo snackbar. */
@Composable
internal fun WorldClockDestination(navController: NavHostController) {
    val vm = appViewModel { graph -> WorldClockViewModel(graph.worldClocks) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    val thai = isThaiLocale()

    val undo = stringResource(R.string.clock_action_undo)
    val removedTemplate = stringResource(R.string.clock_world_removed)
    val texts by rememberUpdatedState(undo to removedTemplate)
    val currentThai by rememberUpdatedState(thai)

    LaunchedEffect(vm) {
        vm.eventFlow.collect { event ->
            when (event) {
                is WorldClockEvent.Removed -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(
                        message = texts.second.format(event.city.name(currentThai)),
                        actionLabel = texts.first,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) vm.restore(event.clock)
                }
            }
        }
    }

    // The add-city search indexes a few hundred zones: do it now, off the main thread.
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { CitySearch.warmUp() } }

    // Leaving reorder mode once fewer than two cities are left.
    LaunchedEffect(state.cities.size) { if (state.loaded && state.cities.size < 2) reordering = false }
    BackHandler(enabled = reordering) { reordering = false }

    val actions = remember(vm) {
        WorldClockActions(
            onAdd = { showAdd = true },
            onOpen = { openId = it.clock.id },
            onRemove = vm::remove,
            onMove = { city, delta -> vm.move(city.clock.id, delta) },
            onReorder = vm::reorder,
        )
    }

    WorldClockScreen(
        state = state,
        actions = actions,
        reordering = reordering,
        snackbarHostState = snackbar,
        topActions = {
            if (reordering) {
                AppIconButton(AppIcons.Check, stringResource(R.string.clock_action_done), onClick = { reordering = false })
            } else {
                TopLevelActions(
                    navController = navController,
                    extraActions = {
                        AppIconButton(AppIcons.Night, stringResource(R.string.clock_world_bedside), onClick = {
                            navController.navigate(BedsideClockRoute) { launchSingleTop = true }
                        })
                        if (state.cities.size >= 2) {
                            AppIconButton(AppIcons.Sort, stringResource(R.string.clock_world_reorder), onClick = { reordering = true })
                        }
                    },
                )
            }
        },
    )

    if (showAdd) {
        AddCitySheet(existing = state.cities, onDismiss = { showAdd = false }, onAdd = vm::add)
    }
    val openCity = openId?.let { id -> state.cities.firstOrNull { it.clock.id == id } }
    if (openCity != null) {
        CityDetailSheet(openCity, onDismiss = { openId = null }, onRemove = { vm.remove(openCity) })
    } else if (openId != null && state.loaded) {
        LaunchedEffect(openId) { openId = null }
    }
}
