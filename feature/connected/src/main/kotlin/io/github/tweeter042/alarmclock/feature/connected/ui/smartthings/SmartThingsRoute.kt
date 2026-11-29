package io.github.tweeter042.alarmclock.feature.connected.ui.smartthings

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsAccount
import io.github.tweeter042.alarmclock.feature.connected.ui.common.UnavailableScreen
import io.github.tweeter042.alarmclock.feature.connected.ui.common.openExternal

/** Settings › Integrations › SmartThings. */
@Composable
internal fun SmartThingsRoute(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val account = graph.smartHome as? SmartThingsAccount
    if (account == null) {
        UnavailableScreen(stringResource(R.string.conn_st_title), onBack)
        return
    }
    val vm = appViewModel { g -> SmartThingsViewModel(g.smartHome as SmartThingsAccount, g.smartHome) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is SmartThingsEvent.OpenUrl -> if (!context.openExternal(event.url)) {
                    snackbar.showSnackbar(resources.getString(R.string.conn_no_browser))
                }
                is SmartThingsEvent.Notice -> snackbar.showSnackbar(noticeText(resources, event))
            }
        }
    }
    SmartThingsScreen(
        state = state,
        actions = SmartThingsActions(
            onShowMode = vm::showMode,
            onSaveToken = vm::saveToken,
            onOpenTokensPage = {
                if (!context.openExternal(account.tokensPageUrl)) vm.showNoBrowser()
            },
            onSaveClient = vm::saveClient,
            onSignIn = vm::signIn,
            onCompleteSignIn = vm::completeSignIn,
            onCheck = vm::check,
            onSetEnabled = vm::setEnabled,
            onRefreshLists = vm::refreshLists,
            onTestDevice = vm::testDevice,
            onRunScene = vm::runScene,
            onDisconnect = vm::disconnect,
        ),
        onBack = onBack,
        snackbarHostState = snackbar,
    )
}

private fun noticeText(resources: Resources, notice: SmartThingsEvent.Notice): String {
    val error = notice.error?.let { e -> (e as? LocalizedError)?.let { resources.getString(it.messageRes) } }
        ?: resources.getString(R.string.conn_st_error_network)
    return when (notice.kind) {
        SmartThingsEvent.Notice.Kind.TOKEN_SAVED -> resources.getString(R.string.conn_st_notice_token_saved)
        SmartThingsEvent.Notice.Kind.TOKEN_SAVED_UNCHECKED -> resources.getString(R.string.conn_st_notice_token_unchecked, error)
        SmartThingsEvent.Notice.Kind.CLIENT_SAVED -> resources.getString(R.string.conn_st_notice_client_saved)
        SmartThingsEvent.Notice.Kind.CONNECTED -> resources.getString(R.string.conn_st_notice_connected)
        SmartThingsEvent.Notice.Kind.SCENE_RAN -> resources.getString(R.string.conn_st_notice_scene_ran, notice.name.orEmpty())
        SmartThingsEvent.Notice.Kind.DEVICE_DONE -> resources.getString(R.string.conn_st_notice_device_done, notice.name.orEmpty())
        SmartThingsEvent.Notice.Kind.DISCONNECTED -> resources.getString(R.string.conn_st_notice_disconnected)
        SmartThingsEvent.Notice.Kind.NO_BROWSER -> resources.getString(R.string.conn_no_browser)
        SmartThingsEvent.Notice.Kind.FAILED -> error
    }
}
