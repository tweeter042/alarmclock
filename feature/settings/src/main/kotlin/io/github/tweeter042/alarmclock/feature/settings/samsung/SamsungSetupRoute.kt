package io.github.tweeter042.alarmclock.feature.settings.samsung

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.reliability.ReliabilityViewModel
import io.github.tweeter042.alarmclock.feature.settings.reliability.TestResultDialog
import io.github.tweeter042.alarmclock.feature.settings.reliability.rememberHealthFixer
import io.github.tweeter042.alarmclock.feature.settings.ui.rememberSystemScreens
import kotlinx.coroutines.launch

/** Settings › Samsung setup: the step-by-step wizard against Samsung's battery management. */
@Composable
internal fun SamsungSetupRoute(onBack: () -> Unit, onOpenWatch: () -> Unit) {
    val graph = LocalAppGraph.current
    val vm = appViewModel { g -> ReliabilityViewModel(g.reliability, g.engine, g.settings, loadIntegrity = false) }
    val reliability by vm.state.collectAsStateWithLifecycle()
    // INFO steps the user has read, as step names (survives rotation).
    var infoReadNames by rememberSaveable { mutableStateOf("") }
    val infoRead = remember(infoReadNames) {
        infoReadNames.split(',').mapNotNull { name -> SamsungStep.entries.firstOrNull { it.name == name } }.toSet()
    }
    val items = remember(reliability.items) { reliability.items.associateBy { it.id } }
    val state = SamsungSetupUiState(
        items = items,
        infoRead = infoRead,
        test = reliability.test,
        lastTestOk = reliability.reliability.lastTestOk,
        lastTestAt = reliability.reliability.lastTestAt,
        loading = reliability.loading,
    )
    val pagerState = rememberPagerState { SamsungSetup.steps.size }
    var openedAtFirstStep by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(reliability.checkedAt) {
        if (openedAtFirstStep || reliability.checkedAt == null) return@LaunchedEffect
        openedAtFirstStep = true
        pagerState.scrollToPage(SamsungSetup.firstOpenStep(items, infoRead))
    }
    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { }
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notOpened = stringResource(R.string.settings_health_not_opened)
    val testLabel = stringResource(R.string.settings_test_alarm_label)
    val fixer = rememberHealthFixer(graph.reliability, onChanged = vm::refresh)
    val screens = rememberSystemScreens()

    SamsungSetupScreen(
        state = state,
        pagerState = pagerState,
        snackbarHostState = snackbar,
        actions = SamsungSetupActions(
            onBack = onBack,
            onOpen = { step ->
                val opened = when (step) {
                    SamsungStep.WATCH -> {
                        onOpenWatch()
                        true
                    }
                    SamsungStep.AUTO_BLOCKER -> screens.open(listOf(Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS)))
                    else -> (SamsungSetup.pendingItem(step, items) ?: step.items.firstOrNull())?.let(fixer::fix) ?: false
                }
                if (!opened) scope.launch { snackbar.showSnackbar(notOpened) }
            },
            onConfirm = { step ->
                if (step.kind == StepKind.INFO) {
                    infoReadNames = (infoRead + step).joinToString(",") { it.name }
                } else {
                    step.items.forEach { vm.setManualConfirmed(it, true) }
                }
            },
            onUndo = { step ->
                if (step.kind == StepKind.INFO) {
                    infoReadNames = (infoRead - step).joinToString(",") { it.name }
                } else {
                    step.items.forEach { vm.setManualConfirmed(it, false) }
                }
            },
            onStartTest = { vm.startTest(testLabel) },
            onCancelTest = vm::cancelTest,
            onFinish = onBack,
        ),
    )
    TestResultDialog(reliability.test, onAnswer = vm::answerTest, onDismiss = vm::cancelTest)
}
