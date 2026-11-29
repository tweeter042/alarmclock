package io.github.tweeter042.alarmclock.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tweeter042.alarmclock.wear.WatchGraph
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ui.theme.WearTheme

/** Routes of the watch app (also used by notifications to open a screen). */
object Routes {
    const val HOME = "home"
    const val NAP = "nap"
    const val TIMERS = "timers"
    const val TIMER_NEW = "timers/new"
    const val STOPWATCH = "stopwatch"
    const val INFO = "info"

    /** One of the phone's timers ("On phone"), by the phone's timer id; not opened from intents. */
    const val PHONE_TIMER = "timers/phone/{id}"

    fun phoneTimer(id: Long) = "timers/phone/$id"

    val all = setOf(HOME, NAP, TIMERS, TIMER_NEW, STOPWATCH, INFO)
}

val LocalWatchGraph = staticCompositionLocalOf<WatchGraph> { error("No WatchGraph provided") }

/** A view model built from the graph (constructor injection, testable with fakes). */
@Composable
inline fun <reified VM : ViewModel> wearViewModel(crossinline create: (WatchGraph) -> VM): VM {
    val graph = LocalWatchGraph.current
    return viewModel(factory = viewModelFactory { initializer { create(graph) } })
}

/**
 * Root of every watch activity: the graph, the synced theme and palette, the phone app's
 * language.
 */
@Composable
fun WearAppRoot(graph: WatchGraph, content: @Composable () -> Unit) {
    val initial = remember(graph) { graph.latest() }
    val state by graph.store.state.collectAsStateWithLifecycle(initialValue = initial)
    CompositionLocalProvider(LocalWatchGraph provides graph) {
        WearTheme(appearance = state?.appearance, language = state?.language ?: WatchState.LANGUAGE_ENGLISH, content = content)
    }
}
