package io.github.tweeter042.alarmclock.shell

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.tweeter042.alarmclock.core.designsystem.component.AppNavigationBar
import io.github.tweeter042.alarmclock.core.designsystem.component.AppNavigationItem
import io.github.tweeter042.alarmclock.core.designsystem.component.ThemedBackground
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.MotionSpec
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.LocalAppSettings
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.ChangelogRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.LeaveRequests
import io.github.tweeter042.alarmclock.core.ui.navigation.LocalLeaveRequests
import io.github.tweeter042.alarmclock.core.ui.navigation.OnboardingRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.TopLevelRoutes
import io.github.tweeter042.alarmclock.core.ui.navigation.UnsavedWork
import io.github.tweeter042.alarmclock.core.ui.navigation.isRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.isTopLevel
import io.github.tweeter042.alarmclock.core.ui.navigation.navigateToTopLevel
import io.github.tweeter042.alarmclock.feature.alarms.alarmsGraph
import io.github.tweeter042.alarmclock.feature.clock.clockGraph
import io.github.tweeter042.alarmclock.feature.connected.connectedGraph
import io.github.tweeter042.alarmclock.feature.integrations.integrationsGraph
import io.github.tweeter042.alarmclock.feature.missions.missionsGraph
import io.github.tweeter042.alarmclock.feature.settings.settingsGraph
import io.github.tweeter042.alarmclock.feature.sleep.sleepGraph
import io.github.tweeter042.alarmclock.whatsnew.WhatsNewHost

/**
 * The phone app's UI: the navigation graph of every feature, the bottom bar on the top-level
 * screens, the onboarding gate and the "What's new" sheet. Must run inside `AlarmClockAppRoot`.
 *
 * While an alarm or timer needs its ring screen (`RingScreens.wantsScreen`: ringing, a mission,
 * the "Are you awake?" prompt; not a snoozed ring), a "Ringing · <label or time> — Open" banner
 * is shown on every screen, above the bottom bar (at the bottom edge of screens without it), and
 * opens the ring screen: RingActivity is not in Recents, so after Home the banner (and the ring
 * notification) is the way back. It follows `engine.activeRing` and goes away when the ring ends;
 * a failing engine shows no banner.
 *
 * Onboarding gate: the start destination is [OnboardingRoute] until
 * `settings.onboardingCompleted`; when that becomes true the start destination switches to
 * [AlarmsRoute], which also resets the back stack (the onboarding screens are gone).
 *
 * @param pendingDestination a screen requested through `MainIntents`, opened once onboarding is
 *   done; [onPendingHandled] is called when it has been opened (or dropped). Opening it would close
 *   a screen with unsaved work (the alarm editor, see `UnsavedWork`)? That screen is brought back
 *   and asked first: the request stays pending until the user discards the work (then it opens) or
 *   keeps it (then it is dropped).
 */
@Composable
internal fun AppShell(
    pendingDestination: Any?,
    onPendingHandled: (Any) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val onboarded = LocalAppSettings.current.onboardingCompleted
    val startDestination: Any = if (onboarded) AlarmsRoute else OnboardingRoute
    val ringing = rememberRingingBanner(LocalAppGraph.current)
    val context = LocalContext.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    // Before the NavHost attaches its graph there is no entry yet: the start destination
    // (AlarmsRoute once onboarded) is about to show, so the bar is there from the first frame.
    val showBottomBar = onboarded && (destination == null || destination.isTopLevel())
    val selectedTab = TopLevelDestination.entries.firstOrNull { destination.isRoute(it.route) }
        ?: TopLevelDestination.ALARMS.takeIf { destination == null }
    val motion = AppTheme.motion
    val handled by rememberUpdatedState(onPendingHandled)
    val pending by rememberUpdatedState(pendingDestination)
    // The screens shown so far, in order (the back stack itself is not public API): which of them a
    // MainIntents link would close, and whether one has unsaved work.
    val shown = remember(navController) { ShownEntries() }
    LaunchedEffect(navController) { navController.currentBackStackEntryFlow.collect(shown::add) }
    // A screen with unsaved work answers a leave request (UnsavedWork) through these.
    val leaveRequests = remember(navController) {
        object : LeaveRequests {
            override fun discardAndLeave(entry: NavBackStackEntry): Boolean {
                UnsavedWork.settle(entry, discarded = true)
                val target = pending ?: return false
                navController.openOrAsk(target, shown, handled)
                return true
            }

            override fun stay(entry: NavBackStackEntry) {
                UnsavedWork.settle(entry, discarded = false)
                pending?.let(handled)
            }
        }
    }

    CompositionLocalProvider(LocalLeaveRequests provides leaveRequests) {
        ThemedBackground(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // The bar or banner below handles the navigation-bar inset; screens must not add it again.
                        .then(if (showBottomBar || ringing != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
                ) {
                    AppNavHost(navController, startDestination, motion)
                }
                // Keeps showing the last ring while the banner leaves.
                var shownRing by remember { mutableStateOf(ringing) }
                if (ringing != null) shownRing = ringing
                AnimatedVisibility(
                    visible = ringing != null,
                    enter = expandVertically(motion.spec(), expandFrom = Alignment.Bottom) + fadeIn(motion.fade()),
                    exit = shrinkVertically(motion.spec(), shrinkTowards = Alignment.Bottom) + fadeOut(motion.fade()),
                ) {
                    shownRing?.let { ring ->
                        RingingBanner(
                            state = ring,
                            onOpen = { context.openRingScreen(ring.ringId) },
                            // Without the bar below, the banner is the bottom edge.
                            modifier = if (showBottomBar) Modifier else Modifier.navigationBarsPadding(),
                        )
                    }
                }
                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = expandVertically(motion.spec(), expandFrom = Alignment.Top) + fadeIn(motion.fade()),
                    exit = shrinkVertically(motion.spec(), shrinkTowards = Alignment.Top) + fadeOut(motion.fade()),
                ) {
                    ShellNavigationBar(selectedTab, onSelect = { navController.navigateToTopLevel(it.route) })
                }
            }
        }
    }

    LaunchedEffect(pendingDestination, onboarded) {
        val target = pendingDestination ?: return@LaunchedEffect
        if (!onboarded) return@LaunchedEffect
        navController.openOrAsk(target, shown, handled)
    }

    WhatsNewHost(onSeeAllChanges = { navController.navigate(ChangelogRoute) { launchSingleTop = true } })
}

/** The bottom bar: one item per [TopLevelDestination]. */
@Composable
internal fun ShellNavigationBar(selected: TopLevelDestination?, onSelect: (TopLevelDestination) -> Unit, modifier: Modifier = Modifier) {
    AppNavigationBar(modifier) {
        TopLevelDestination.entries.forEach { tab ->
            AppNavigationItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = tab.icon,
                label = stringResource(tab.labelRes),
            )
        }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController, startDestination: Any, motion: MotionSpec) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { enter(motion, pop = false) },
        exitTransition = { exit(motion, pop = false) },
        popEnterTransition = { enter(motion, pop = true) },
        popExitTransition = { exit(motion, pop = true) },
    ) {
        alarmsGraph(navController)
        clockGraph(navController)
        sleepGraph(navController)
        settingsGraph(navController)
        integrationsGraph(navController)
        connectedGraph(navController)
        missionsGraph(navController)
    }
}

/** Tabs cross-fade; screens pushed on top slide in slightly from the side (back reverses it). */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(motion: MotionSpec, pop: Boolean): EnterTransition {
    val fade = fadeIn(motion.fade(motion.mediumMillis))
    if (isTabSwitch()) return fade
    return fade + slideInHorizontally(motion.spec()) { width -> (if (pop) -width else width) / SLIDE_FRACTION }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(motion: MotionSpec, pop: Boolean): ExitTransition {
    val fade = fadeOut(motion.fade(motion.shortMillis))
    if (isTabSwitch()) return fade
    return fade + slideOutHorizontally(motion.spec()) { width -> (if (pop) width else -width) / SLIDE_FRACTION }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.isTopLevel() && targetState.destination.isTopLevel()

private const val SLIDE_FRACTION = 10

/**
 * The back stack entries shown so far, in the order they were shown (a later one lies above an
 * earlier one while both are on the back stack). Entries restored below a restored tab were never
 * shown and count as older than all of them.
 */
internal class ShownEntries {
    private var next = 0L
    private val order = LinkedHashMap<String, Pair<Long, NavBackStackEntry>>()

    fun add(entry: NavBackStackEntry) {
        order.values.removeAll { (_, e) -> e.lifecycle.currentState == Lifecycle.State.DESTROYED }
        val known = order[entry.id]
        order[entry.id] = (known?.first ?: next++) to entry
    }

    /** When [entry] was first shown; -1 if never. */
    fun orderOf(entry: NavBackStackEntry): Long = order[entry.id]?.first ?: -1L

    /** Entries still on the back stack, most recently shown first. */
    fun live(): List<NavBackStackEntry> = order.values
        .filter { (_, e) -> e.lifecycle.currentState != Lifecycle.State.DESTROYED }
        .sortedByDescending { (seq, _) -> seq }
        .map { (_, e) -> e }
}

/**
 * Opens [route] ([open]) and reports it [handled] — unless that would close a screen with unsaved
 * work (`UnsavedWork`): then the topmost such screen is brought back (the screens above it close)
 * and asked to confirm; the request stays pending until it answers (`LeaveRequests`).
 */
private fun NavHostController.openOrAsk(route: Any, shown: ShownEntries, handled: (Any) -> Unit) {
    val unsaved = unsavedWorkClosedBy(route, shown)
    if (unsaved == null) {
        open(route)
        handled(route)
        return
    }
    while (currentBackStackEntry !== unsaved) {
        if (!popBackStack()) break
    }
    UnsavedWork.requestLeave(unsaved)
}

/**
 * The topmost screen with unsaved work that [open] would close for [route]: for the alarm list
 * every screen above it, for another tab the screens above the current tab (screens other than tabs
 * always lie above the last tab), for a screen that is brought back the ones shown after it.
 * Opening any other screen closes nothing (it opens on top).
 */
private fun NavHostController.unsavedWorkClosedBy(route: Any, shown: ShownEntries): NavBackStackEntry? {
    val start = graph.findStartDestination()
    val candidates = shown.live().filter(UnsavedWork::has)
    return when {
        start.hasRoute(route::class) -> candidates.firstOrNull { it.destination.id != start.id }
        route in TopLevelRoutes.all -> candidates.firstOrNull { !it.destination.isTopLevel() }
        isOpen(route) -> {
            val target = getBackStackEntry(route)
            candidates.firstOrNull { it !== target && shown.orderOf(it) > shown.orderOf(target) }
        }
        else -> null
    }
}

/**
 * Opens a screen requested through `MainIntents` (notifications, widgets, tiles, shortcuts):
 * - The alarm list (the start destination): every screen above it closes.
 * - Another bottom-bar tab: the screens open above the current tab close first, then the tab is
 *   switched to like a tap on the bottom bar. Closing them without keeping their state matters:
 *   the tab switch saves what it leaves as part of the tab, so a notification's screen would come
 *   back the next time that tab (the alarm list above all) is chosen.
 * - Any other screen opens above the current one. If it is open already (with the same
 *   arguments: the editor of the same alarm), it is brought back, the screens above it closing,
 *   instead of being opened a second time.
 */
private fun NavHostController.open(route: Any) {
    val start = graph.findStartDestination()
    when {
        start.hasRoute(route::class) -> popBackStack(start.id, inclusive = false)
        route in TopLevelRoutes.all -> {
            closeScreensAboveTheTab()
            navigateToTopLevel(route)
        }
        isOpen(route) -> popBackStack(route, inclusive = false)
        else -> navigate(route)
    }
}

/**
 * Pops every screen above the current bottom-bar tab, without saving their state. The alarm list
 * at the bottom of the back stack is a tab too, so this always stops at a tab.
 */
private fun NavHostController.closeScreensAboveTheTab() {
    while (!currentDestination.isTopLevel()) {
        if (!popBackStack()) return
    }
}

/** True if [route], arguments included, is on the back stack. */
private fun NavHostController.isOpen(route: Any): Boolean = try {
    getBackStackEntry(route)
    true
} catch (e: IllegalArgumentException) {
    false
}
