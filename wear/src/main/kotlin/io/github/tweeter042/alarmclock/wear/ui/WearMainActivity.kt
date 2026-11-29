package io.github.tweeter042.alarmclock.wear.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.ui.home.HomeRoute
import io.github.tweeter042.alarmclock.wear.ui.info.InfoRoute
import io.github.tweeter042.alarmclock.wear.ui.nap.NapRoute
import io.github.tweeter042.alarmclock.wear.ui.stopwatch.StopwatchRoute
import io.github.tweeter042.alarmclock.wear.ui.timers.PhoneTimerRoute
import io.github.tweeter042.alarmclock.wear.ui.timers.TimerPickerRoute
import io.github.tweeter042.alarmclock.wear.ui.timers.TimersRoute
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.launch

/**
 * The watch app: alarms (home), nap, timers, stopwatch, watch & sync. Opening it catches up with
 * the phone's state items (in case a change was missed) and checks the phone connection.
 */
class WearMainActivity : ComponentActivity() {

    private var route by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        route = routeOf(intent)
        val graph = watchGraph()
        setContent {
            WearAppRoot(graph) {
                WearApp(startRoute = route) { route = null }
            }
        }
        lifecycleScope.launch {
            runCatching {
                graph.sync.catchUp()
                val state = graph.store.current()
                val reachable = graph.commands.checkPhone()
                // First start, or the phone never sent its alarms: ask for them.
                if (reachable && state.alarms == null) graph.commands.requestSync()
            }.onFailure { WatchLog.ui.w("Start-up sync failed", it) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        routeOf(intent)?.let { route = it }
    }

    private fun routeOf(intent: Intent?): String? = intent?.getStringExtra(EXTRA_ROUTE)?.takeIf { it in Routes.all }

    companion object {
        const val EXTRA_ROUTE = "route"
    }
}

@Composable
fun WearApp(startRoute: String?, onRouteShown: () -> Unit) {
    val navController = rememberSwipeDismissableNavController()
    LaunchedEffect(startRoute) {
        if (startRoute != null && startRoute != Routes.HOME) {
            navController.navigate(startRoute) { launchSingleTop = true }
            onRouteShown()
        }
    }
    AppScaffold(timeText = { TimeText() }) {
        WearNavHost(navController)
    }
}

@Composable
private fun WearNavHost(navController: NavHostController) {
    SwipeDismissableNavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeRoute(
                onNap = { navController.navigate(Routes.NAP) },
                onTimers = { navController.navigate(Routes.TIMERS) },
                onStopwatch = { navController.navigate(Routes.STOPWATCH) },
                onInfo = { navController.navigate(Routes.INFO) },
            )
        }
        composable(Routes.NAP) { NapRoute(onDone = { navController.popBackStack() }) }
        composable(Routes.TIMERS) {
            TimersRoute(onNewTimer = { navController.navigate(Routes.TIMER_NEW) }, onPhoneTimer = { navController.navigate(Routes.phoneTimer(it)) })
        }
        composable(Routes.PHONE_TIMER) { entry ->
            val id = entry.arguments?.getString("id")?.toLongOrNull()
            if (id == null) LaunchedEffect(Unit) { navController.popBackStack() } else PhoneTimerRoute(id, onGone = { navController.popBackStack() })
        }
        composable(Routes.TIMER_NEW) { TimerPickerRoute(onStarted = { navController.popBackStack() }) }
        composable(Routes.STOPWATCH) { StopwatchRoute() }
        composable(Routes.INFO) { InfoRoute() }
    }
}
