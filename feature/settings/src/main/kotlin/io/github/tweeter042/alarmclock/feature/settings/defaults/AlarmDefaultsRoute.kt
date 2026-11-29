package io.github.tweeter042.alarmclock.feature.settings.defaults

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.feature.settings.R

/** Settings › Alarm defaults. */
@Composable
internal fun AlarmDefaultsRoute(onBack: () -> Unit) {
    val vm = appViewModel { g -> AlarmDefaultsViewModel(g.settings, g.engine) }
    val defaults by vm.defaults.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()
    val (tone, vibration) = rememberPreviews()
    val snackbar = remember { SnackbarHostState() }
    val testLabel = stringResource(R.string.settings_defaults_test_label)
    val scheduled = stringResource(R.string.settings_defaults_test_scheduled)
    val failed = stringResource(R.string.settings_test_error)
    LaunchedEffect(testResult) {
        val result = testResult ?: return@LaunchedEffect
        vm.consumeTestResult()
        snackbar.showSnackbar(if (result) scheduled else failed)
    }
    val alarm = defaults
    if (alarm == null) {
        LoadingState()
        return
    }
    AlarmDefaultsScreen(
        alarm = alarm,
        snackbarHostState = snackbar,
        actions = AlarmDefaultsActions(
            onBack = onBack,
            onChange = vm::update,
            onTest = {
                tone.stop()
                vibration.stop()
                vm.test(testLabel)
            },
            tonePreview = tone,
            vibrationPreview = vibration,
        ),
    )
}
