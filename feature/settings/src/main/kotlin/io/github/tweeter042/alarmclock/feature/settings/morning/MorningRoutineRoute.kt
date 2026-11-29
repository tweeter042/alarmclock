package io.github.tweeter042.alarmclock.feature.settings.morning

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.feature.settings.R
import kotlinx.coroutines.launch

/** Settings › Morning routine. */
@Composable
internal fun MorningRoutineRoute(onBack: () -> Unit) {
    val vm = appViewModel { g -> MorningRoutineViewModel(g.routine, g.settings, g.news) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.settings_morning_feed_saved)
    MorningRoutineScreen(
        state = state,
        snackbarHostState = snackbar,
        actions = MorningRoutineActions(
            onBack = onBack,
            onAdd = vm::add,
            onRename = vm::rename,
            onToggle = vm::setEnabled,
            onDelete = vm::delete,
            onMove = vm::move,
            onRoutineEnabled = vm::setRoutineEnabled,
            onQuotesEnabled = vm::setQuotesEnabled,
            onSaveFeed = { url ->
                vm.saveFeedUrl(url).also { ok -> if (ok) scope.launch { snackbar.showSnackbar(saved) } }
            },
            onTestFeed = vm::testFeed,
            onFeedEdited = vm::clearFeedTest,
        ),
    )
}
