package io.github.tweeter042.alarmclock.feature.clock.stopwatch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.TopLevelActions
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.LocalUiClock
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.notification.ClockControllers

/** The Stopwatch tab destination. */
@Composable
internal fun StopwatchDestination(navController: NavHostController) {
    val context = LocalContext.current
    val clock = LocalUiClock.current
    val appContext = context.applicationContext
    val vm = appViewModel { graph -> StopwatchViewModel(graph.stopwatch, ClockControllers.stopwatch(appContext, graph, clock::now)) }
    val state by vm.state.collectAsStateWithLifecycle()
    val formatters = rememberUiFormatters()
    val actions = remember(vm) { StopwatchActions(onToggle = vm::toggle, onLap = vm::lap, onReset = vm::reset) }
    StopwatchScreen(
        state = state,
        actions = actions,
        topActions = {
            TopLevelActions(
                navController = navController,
                extraActions = {
                    if (state.laps.isNotEmpty()) {
                        AppIconButton(
                            icon = AppIcons.Share,
                            contentDescription = stringResource(R.string.clock_stopwatch_share_title),
                            onClick = { shareLaps(context, state.stopwatch, clock.now(), formatters) },
                        )
                    }
                },
            )
        },
    )
}

/** Shares the laps as plain text (ACTION_SEND) through the system share sheet. */
internal fun shareLaps(context: Context, stopwatch: StopwatchState, now: Long, formatters: UiFormatters) {
    val text = lapsText(context, stopwatch, now, formatters)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.clock_stopwatch_title))
        .putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.clock_stopwatch_share_title)))
    } catch (e: ActivityNotFoundException) {
        Log.w("AlarmClock/Stopwatch", "No app can share text", e)
    }
}

/** "Stopwatch: 01:23.45" and one line per lap, in the app language and numerals. */
internal fun lapsText(context: Context, stopwatch: StopwatchState, now: Long, formatters: UiFormatters): String =
    StopwatchMath.shareText(
        state = stopwatch,
        now = now,
        header = { total -> context.getString(R.string.clock_stopwatch_share_header, formatters.time.localize(total)) },
        line = { number, lap, total ->
            context.getString(R.string.clock_stopwatch_share_line, formatters.time.number(number), formatters.time.localize(lap), formatters.time.localize(total))
        },
    )
