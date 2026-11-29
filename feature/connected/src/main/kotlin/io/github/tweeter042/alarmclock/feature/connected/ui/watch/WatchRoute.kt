package io.github.tweeter042.alarmclock.feature.connected.ui.watch

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.ui.common.UnavailableScreen
import io.github.tweeter042.alarmclock.feature.connected.wear.WatchAccount

/** Settings › Integrations › Galaxy Watch. */
@Composable
internal fun WatchRoute(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    if (graph.wear !is WatchAccount) {
        UnavailableScreen(stringResource(R.string.conn_watch_title), onBack)
        return
    }
    val vm = appViewModel { g -> WatchViewModel(g.wear as WatchAccount, g.settings, g.alarms) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val testLabel = stringResource(R.string.conn_watch_test_label)
    val formatters = rememberUiFormatters()
    LifecycleResumeEffect(vm) {
        vm.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(vm) {
        vm.notices.collect { notice -> snackbar.showSnackbar(noticeText(resources, notice, formatters.time::number)) }
    }
    WatchScreen(
        state = state,
        actions = WatchActions(
            onRefresh = vm::refresh,
            onSyncNow = vm::syncNow,
            onSetSync = vm::setSyncEnabled,
            onSetThemeFollows = vm::setThemeFollowsPhone,
            onSetDefaultMode = vm::setDefaultMode,
            onTestVibration = { vm.testVibration(testLabel) },
        ),
        onBack = onBack,
        snackbarHostState = snackbar,
    )
}

private fun noticeText(resources: Resources, notice: WatchNotice, number: (Int) -> String): String = when (notice.kind) {
    WatchNotice.Kind.SYNCED -> resources.getQuantityString(R.plurals.conn_watch_notice_synced, notice.count, number(notice.count))
    WatchNotice.Kind.SYNCED_NO_WATCH -> resources.getString(R.string.conn_watch_notice_synced_later)
    WatchNotice.Kind.SYNC_FAILED -> resources.getString(R.string.conn_watch_notice_failed)
    WatchNotice.Kind.TEST_SENT -> resources.getQuantityString(R.plurals.conn_watch_notice_test_sent, notice.count, number(notice.count))
    WatchNotice.Kind.NO_WATCH -> resources.getString(R.string.conn_watch_notice_no_watch)
    WatchNotice.Kind.MODE_SAVED -> resources.getString(R.string.conn_watch_notice_mode_saved)
    WatchNotice.Kind.MODE_APPLIED -> resources.getQuantityString(R.plurals.conn_watch_notice_mode_applied, notice.count, number(notice.count))
}
