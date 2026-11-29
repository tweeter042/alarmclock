package io.github.tweeter042.alarmclock.feature.settings.reliability

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.feature.settings.R
import kotlinx.coroutines.launch

/** Settings › Reliability: the health check, test alarm, integrity report and protection settings. */
@Composable
internal fun ReliabilityRoute(
    onBack: () -> Unit,
    onOpenWatch: () -> Unit,
    onOpenSmartThings: () -> Unit,
    onOpenSamsungSetup: () -> Unit,
) {
    val graph = LocalAppGraph.current
    val vm = appViewModel { g -> ReliabilityViewModel(g.reliability, g.engine, g.settings) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val fixer = rememberHealthFixer(graph.reliability, onChanged = vm::refresh)
    val testLabel = stringResource(R.string.settings_test_alarm_label)
    val notOpened = stringResource(R.string.settings_health_not_opened)
    val repairedText = stringResource(R.string.settings_integrity_repaired)
    val nothingMissingText = stringResource(R.string.settings_integrity_nothing_missing)
    val repairFailedText = stringResource(R.string.settings_integrity_failed)
    val testErrorText = stringResource(R.string.settings_test_error)

    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { }
    }
    LaunchedEffect(state.repairResult) {
        val result = state.repairResult ?: return@LaunchedEffect
        vm.consumeRepairResult()
        snackbar.showSnackbar(
            when (result) {
                RepairResult.REPAIRED -> repairedText
                RepairResult.NOTHING_MISSING -> nothingMissingText
                RepairResult.FAILED -> repairFailedText
            },
        )
    }
    LaunchedEffect(state.testError) {
        if (!state.testError) return@LaunchedEffect
        vm.consumeTestError()
        snackbar.showSnackbar(testErrorText)
    }

    ReliabilityScreen(
        state = state,
        actions = ReliabilityActions(
            onBack = onBack,
            onRefresh = vm::refresh,
            item = HealthItemActions(
                onAction = { item ->
                    when (HealthCopy.of(item.id).action) {
                        HealthAction.TEST_ALARM -> vm.startTest(testLabel)
                        HealthAction.REPAIR -> vm.repair()
                        HealthAction.OPEN_WATCH -> onOpenWatch()
                        HealthAction.OPEN_SMARTTHINGS -> onOpenSmartThings()
                        HealthAction.NONE -> Unit
                        HealthAction.OPEN_SETTINGS, HealthAction.REQUEST_NOTIFICATIONS, HealthAction.CONFIRM_MANUAL ->
                            if (!fixer.fix(item.id)) scope.launch { snackbar.showSnackbar(notOpened) }
                    }
                },
                onConfirm = vm::setManualConfirmed,
            ),
            onStartTest = { vm.startTest(testLabel) },
            onCancelTest = vm::cancelTest,
            onRepair = vm::repair,
            onOpenSamsungSetup = onOpenSamsungSetup,
            onGuardChange = vm::setGuardService,
            onUpcomingNotice = vm::setUpcomingNotice,
            onMissedNotice = vm::setMissedAlarmNotice,
            onRebootGrace = vm::setRebootGrace,
        ),
        snackbarHostState = snackbar,
    )
    TestResultDialog(state.test, onAnswer = vm::answerTest, onDismiss = vm::cancelTest)
}
