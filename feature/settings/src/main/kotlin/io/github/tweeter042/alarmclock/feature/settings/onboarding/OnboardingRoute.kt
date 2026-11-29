package io.github.tweeter042.alarmclock.feature.settings.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.ui.LocalAppGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.locale.AppLocales
import io.github.tweeter042.alarmclock.feature.settings.reliability.rememberHealthFixer
import kotlinx.coroutines.launch

/**
 * First-run onboarding (the start destination until `settings.onboardingCompleted`). Finishing
 * sets the flag; the app shell then shows the alarm list and drops onboarding from the back stack.
 */
@Composable
internal fun OnboardingRoute(onSamsungSetup: () -> Unit, onWatchSetup: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val graph = LocalAppGraph.current
    val vm = appViewModel { g -> OnboardingViewModel(g.settings, g.reliability) }
    val state by vm.state.collectAsStateWithLifecycle()
    val language = remember(context, configuration) { AppLocales.currentLanguage(context) }
    val pagerState = rememberPagerState { state.steps.size }
    val scope = rememberCoroutineScope()
    val fixer = rememberHealthFixer(graph.reliability, onChanged = vm::refreshPermissions)
    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }
    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { }
    }
    OnboardingScreen(
        state = state,
        language = language,
        pagerState = pagerState,
        actions = OnboardingActions(
            onLanguage = { chosen ->
                vm.mirrorLanguage(chosen)
                // Android recreates the activity in the new language; the pager keeps its page.
                AppLocales.setLanguage(context, chosen)
            },
            onTheme = vm::selectTheme,
            onAllow = { id -> fixer.fix(id) },
            onSamsungSetup = onSamsungSetup,
            onWatchSetup = onWatchSetup,
            onFinish = vm::finish,
        ),
    )
}
