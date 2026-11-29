package io.github.tweeter042.alarmclock.feature.connected.ui.health

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.feature.connected.health.HealthConnectSetup
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import io.github.tweeter042.alarmclock.feature.connected.ui.common.startSafely

/** Settings › Integrations › Health Connect. */
@Composable
internal fun HealthConnectRoute(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val setup = graph.health as? HealthConnectSetup
    val context = LocalContext.current
    val vm = appViewModel { g ->
        HealthConnectViewModel(g.health, samsungHealthInstalled = { (g.health as? HealthConnectSetup)?.samsungHealthIntent() != null })
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val contract = remember(setup) { setup?.permissionContract() }
    val launcher = contract?.let { rememberLauncherForActivityResult(it) { vm.refresh() } }
    LifecycleResumeEffect(vm) {
        vm.refresh()
        onPauseOrDispose { }
    }
    HealthConnectScreen(
        state = state,
        actions = HealthConnectActions(
            onGrant = {
                val permissions = setup?.permissions
                if (launcher != null && permissions != null) {
                    runCatching { launcher.launch(permissions) }.onFailure { ConnLog.w(ConnLog.HEALTH, "Permission screen not opened", it) }
                }
            },
            onOpenHealthConnect = { context.startSafely(setup?.settingsIntent()) },
            onInstall = { context.startSafely(setup?.installIntent()) },
            onReload = vm::loadLatest,
            onOpenSamsungHealth = { context.startSafely(setup?.samsungHealthIntent()) },
        ),
        onBack = onBack,
    )
}
