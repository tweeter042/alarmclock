package io.github.tweeter042.alarmclock.feature.settings.samsung

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBackButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.reliability.TestAlarmCard
import io.github.tweeter042.alarmclock.feature.settings.reliability.TestAlarmState
import io.github.tweeter042.alarmclock.feature.settings.ui.NumberedSteps
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusPill
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe
import kotlinx.coroutines.launch

data class SamsungSetupUiState(
    val items: Map<HealthItemId, HealthItem> = emptyMap(),
    val infoRead: Set<SamsungStep> = emptySet(),
    val test: TestAlarmState = TestAlarmState.Idle,
    val lastTestOk: Boolean? = null,
    val lastTestAt: Long? = null,
    val loading: Boolean = false,
) {
    fun isDone(step: SamsungStep): Boolean = SamsungSetup.isDone(step, items, infoRead)
    val progress: Float get() = SamsungSetup.progress(items, infoRead)
    val doneCount: Int get() = SamsungSetup.steps.count(::isDone)
}

data class SamsungSetupActions(
    val onBack: () -> Unit = {},
    /** "Open setting" of a step (settings screen, watch settings, security settings). */
    val onOpen: (SamsungStep) -> Unit = {},
    /** "I've done this" / "Got it". */
    val onConfirm: (SamsungStep) -> Unit = {},
    /** "Not done yet" (undo a confirmation). */
    val onUndo: (SamsungStep) -> Unit = {},
    val onStartTest: () -> Unit = {},
    val onCancelTest: () -> Unit = {},
    val onFinish: () -> Unit = {},
)

/** The Samsung setup wizard: one page per step, progress on top, actions in the reachable bottom area. */
@Composable
internal fun SamsungSetupScreen(
    state: SamsungSetupUiState,
    pagerState: PagerState,
    actions: SamsungSetupActions,
    snackbarHostState: SnackbarHostState? = null,
) {
    val steps = SamsungSetup.steps
    val tokens = AppTheme.tokens
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage.coerceIn(0, steps.lastIndex)
    val step = steps[page]
    AppScaffold(
        title = stringResource(R.string.settings_samsung_title),
        navigationIcon = { AppBackButton(onClick = actions.onBack) },
        snackbarHostState = snackbarHostState,
        bottomBar = {
            WizardBottomBar(
                step = step,
                state = state,
                isFirst = page == 0,
                isLast = page == steps.lastIndex,
                actions = actions,
                onPrevious = { scope.launch { pagerState.animateScrollToPage(page - 1) } },
                onNext = { scope.launch { pagerState.animateScrollToPage(page + 1) } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())) {
            WizardProgress(page, steps.size, state.doneCount, state.progress)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag(SettingsTestTags.SAMSUNG_SETUP),
                beyondViewportPageCount = 0,
            ) { index ->
                StepPage(steps[index], state, actions)
            }
        }
    }
}

@Composable
private fun WizardProgress(page: Int, total: Int, done: Int, progress: Float) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val position = stringResource(R.string.settings_samsung_step_of, formatters.time.number(page + 1), formatters.time.number(total))
    val doneText = stringResource(R.string.settings_samsung_done_of, formatters.time.number(done), formatters.time.number(total))
    Column(Modifier.fillMaxWidth().padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(position, style = tokens.typography.labelLarge.thaiSafe(position), color = tokens.colors.onBackground, modifier = Modifier.weight(1f))
            Text(doneText, style = tokens.typography.labelMedium.thaiSafe(doneText), color = tokens.colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(tokens.spacing.xs))
        AppLinearProgress(progress = progress, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun StepPage(step: SamsungStep, state: SamsungSetupUiState, actions: SamsungSetupActions) {
    val tokens = AppTheme.tokens
    val copy = SamsungStepCopy.of(step)
    val done = state.isDone(step)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        StepIllustration(step)
        OpenUnderIllustration(step, state, actions)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val title = stringResource(copy.title)
            Text(
                text = title,
                style = tokens.typography.titleLarge.thaiSafe(title),
                color = tokens.colors.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Spacer(Modifier.width(tokens.spacing.sm))
            StepStatus(step, done)
        }
        val why = stringResource(copy.why)
        Text(why, style = tokens.typography.bodyLarge.thaiSafe(why), color = tokens.colors.onBackground)
        val how = stringResource(R.string.settings_health_how)
        Text(how, style = tokens.typography.titleSmall.thaiSafe(how), color = tokens.colors.onBackground)
        NumberedSteps(stringArrayResource(copy.steps).toList())
        if (step.kind == StepKind.MANUAL || step == SamsungStep.AUTO_BLOCKER) {
            val note = stringResource(R.string.settings_samsung_menu_note)
            Text(note, style = tokens.typography.bodySmall.thaiSafe(note), color = tokens.colors.onSurfaceVariant)
        }
        if (step == SamsungStep.TEST_ALARM) {
            TestAlarmCard(
                test = state.test,
                lastTestOk = state.lastTestOk,
                lastTestAt = state.lastTestAt,
                onStart = actions.onStartTest,
                onCancel = actions.onCancelTest,
            )
        }
        Spacer(Modifier.height(tokens.spacing.lg))
    }
}

@Composable
private fun StepStatus(step: SamsungStep, done: Boolean) {
    when {
        done -> StatusPill(stringResource(R.string.settings_samsung_status_done), StatusTone.GOOD)
        step.optional -> StatusPill(stringResource(R.string.settings_samsung_status_optional), StatusTone.NEUTRAL)
        else -> StatusPill(stringResource(R.string.settings_samsung_status_todo), StatusTone.WARNING)
    }
}

/** The secondary "Open …" button of a step, shown under its illustration (what the picture points to). */
@Composable
private fun OpenUnderIllustration(step: SamsungStep, state: SamsungSetupUiState, actions: SamsungSetupActions) {
    val copy = SamsungStepCopy.of(step)
    val show = when (step.kind) {
        StepKind.MANUAL -> step.items.firstOrNull()?.let { state.items[it] }?.fixable == true
        StepKind.INFO -> true
        StepKind.AUTOMATIC, StepKind.TEST -> false
    }
    if (!show) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        AppButton(
            text = stringResource(copy.openLabel),
            onClick = { actions.onOpen(step) },
            variant = AppButtonVariant.Tonal,
            size = AppButtonSize.Small,
            leadingIcon = AppIcons.Settings,
        )
    }
}

/**
 * The reachable bottom area: at most one step action (allow, "I've done this", "Got it" or undo)
 * above Back / Next, so the steps stay visible above it.
 */
@Composable
private fun WizardBottomBar(
    step: SamsungStep,
    state: SamsungSetupUiState,
    isFirst: Boolean,
    isLast: Boolean,
    actions: SamsungSetupActions,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val tokens = AppTheme.tokens
    val done = state.isDone(step)
    val copy = SamsungStepCopy.of(step)
    val manualItem = step.items.firstOrNull()?.let { state.items[it] }
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
    ) {
        val wide = Modifier.fillMaxWidth()
        when (step.kind) {
            StepKind.AUTOMATIC -> if (!done) {
                AppButton(text = stringResource(copy.openLabel), onClick = { actions.onOpen(step) }, leadingIcon = AppIcons.Settings, modifier = wide)
            }
            StepKind.MANUAL -> when {
                done -> AppButton(text = stringResource(R.string.settings_health_undo_confirm), onClick = { actions.onUndo(step) }, variant = AppButtonVariant.Text, modifier = wide)
                manualItem == null || manualItem.status == HealthStatus.MANUAL_UNCONFIRMED ->
                    AppButton(text = stringResource(R.string.settings_health_confirm), onClick = { actions.onConfirm(step) }, leadingIcon = AppIcons.Check, modifier = wide)
            }
            StepKind.INFO -> if (!done) {
                AppButton(text = stringResource(R.string.settings_health_confirm_noted), onClick = { actions.onConfirm(step) }, leadingIcon = AppIcons.Check, modifier = wide)
            }
            StepKind.TEST -> Unit
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AppButton(
                text = stringResource(R.string.settings_samsung_previous),
                onClick = onPrevious,
                enabled = !isFirst,
                variant = AppButtonVariant.Text,
                size = AppButtonSize.Small,
                leadingIcon = AppIcons.ChevronLeft,
            )
            Spacer(Modifier.weight(1f))
            if (isLast) {
                AppButton(
                    text = stringResource(R.string.settings_samsung_finish),
                    onClick = actions.onFinish,
                    variant = if (done) AppButtonVariant.Primary else AppButtonVariant.Secondary,
                    size = AppButtonSize.Small,
                    modifier = Modifier.testTag(SettingsTestTags.SAMSUNG_NEXT),
                )
            } else {
                AppButton(
                    text = stringResource(if (done) R.string.settings_samsung_next else R.string.settings_samsung_skip),
                    onClick = onNext,
                    variant = if (done) AppButtonVariant.Primary else AppButtonVariant.Secondary,
                    trailingIcon = AppIcons.ChevronRight,
                    size = AppButtonSize.Small,
                    modifier = Modifier.testTag(SettingsTestTags.SAMSUNG_NEXT),
                )
            }
        }
    }
}
