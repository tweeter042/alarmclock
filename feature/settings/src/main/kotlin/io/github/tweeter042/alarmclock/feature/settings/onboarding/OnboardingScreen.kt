package io.github.tweeter042.alarmclock.feature.settings.onboarding

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppLinearProgress
import io.github.tweeter042.alarmclock.core.designsystem.component.AppRadioButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppScaffold
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.readableAccent
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.preview.ThemePreviewCard
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.appearance.LauncherIcon
import io.github.tweeter042.alarmclock.feature.settings.appearance.isDark
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthCopy
import io.github.tweeter042.alarmclock.feature.settings.ui.InfoCard
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusIcon
import io.github.tweeter042.alarmclock.feature.settings.ui.StatusTone
import io.github.tweeter042.alarmclock.feature.settings.ui.nativeNameRes
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe
import kotlinx.coroutines.launch

data class OnboardingActions(
    val onLanguage: (AppLanguage) -> Unit = {},
    val onTheme: (ThemeId) -> Unit = {},
    val onAllow: (HealthItemId) -> Unit = {},
    val onSamsungSetup: () -> Unit = {},
    val onWatchSetup: () -> Unit = {},
    val onFinish: () -> Unit = {},
)

internal fun OnboardingStep.titleRes(): Int = when (this) {
    OnboardingStep.LANGUAGE -> R.string.settings_onboarding_language_title
    OnboardingStep.THEME -> R.string.settings_onboarding_theme_title
    OnboardingStep.PERMISSIONS -> R.string.settings_onboarding_permissions_title
    OnboardingStep.SAMSUNG -> R.string.settings_onboarding_samsung_title
    OnboardingStep.WATCH -> R.string.settings_onboarding_watch_title
    OnboardingStep.DONE -> R.string.settings_onboarding_done_title
}

/** The onboarding pager with its progress and navigation in the reachable bottom area. */
@Composable
internal fun OnboardingScreen(
    state: OnboardingUiState,
    language: AppLanguage,
    pagerState: PagerState,
    actions: OnboardingActions,
) {
    val steps = state.steps
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage.coerceIn(0, steps.lastIndex)
    val step = steps[page]
    AppScaffold(
        title = stringResource(step.titleRes()),
        bottomBar = {
            OnboardingBottomBar(
                page = page,
                count = steps.size,
                finishing = state.finishing,
                onBack = { scope.launch { pagerState.animateScrollToPage(page - 1) } },
                onNext = { scope.launch { pagerState.animateScrollToPage(page + 1) } },
                onFinish = actions.onFinish,
            )
        },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
                .testTag(SettingsTestTags.ONBOARDING),
            beyondViewportPageCount = 0,
        ) { index ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppTheme.spacing.screen, vertical = AppTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md),
            ) {
                when (steps[index]) {
                    OnboardingStep.LANGUAGE -> LanguagePage(language, actions.onLanguage)
                    OnboardingStep.THEME -> ThemePage(state.settings ?: AppSettings(), actions.onTheme)
                    OnboardingStep.PERMISSIONS -> PermissionsPage(state.permissions, state.checking, actions.onAllow)
                    OnboardingStep.SAMSUNG -> SamsungPage(actions.onSamsungSetup)
                    OnboardingStep.WATCH -> WatchPage(actions.onWatchSetup)
                    OnboardingStep.DONE -> DonePage(state.permissions)
                }
                Spacer(Modifier.height(AppTheme.spacing.lg))
            }
        }
    }
}

@Composable
private fun PageText(text: String) {
    Text(text, style = AppTheme.typography.bodyLarge.thaiSafe(text), color = AppTheme.colors.onBackground)
}

@Composable
private fun LanguagePage(language: AppLanguage, onLanguage: (AppLanguage) -> Unit) {
    val tokens = AppTheme.tokens
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        LauncherIcon(AppIconVariant.DEFAULT, size = 88.dp)
        Spacer(Modifier.height(tokens.spacing.md))
        val welcome = stringResource(R.string.settings_onboarding_welcome)
        Text(welcome, style = tokens.typography.headlineSmall.thaiSafe(welcome), color = tokens.colors.onBackground, textAlign = TextAlign.Center)
        val pick = stringResource(R.string.settings_onboarding_language_body)
        Text(pick, style = tokens.typography.bodyLarge.thaiSafe(pick), color = tokens.colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        // English first, then Thai, each named in its own language.
        listOf(AppLanguage.ENGLISH, AppLanguage.THAI).forEach { option ->
            val selected = option == language
            val name = stringResource(option.nativeNameRes())
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                variant = if (selected) AppCardVariant.Emphasis else AppCardVariant.Default,
                contentPadding = PaddingValues(0.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { if (!selected) onLanguage(option) })
                        .padding(horizontal = tokens.spacing.card, vertical = tokens.spacing.md),
                ) {
                    AppRadioButton(selected = selected, onClick = null)
                    Spacer(Modifier.width(tokens.spacing.lg))
                    Text(name, style = tokens.typography.titleLarge.thaiSafe(name), color = LocalContentColor.current)
                }
            }
        }
    }
    val note = stringResource(R.string.settings_onboarding_language_note)
    Text(note, style = tokens.typography.bodySmall.thaiSafe(note), color = tokens.colors.onSurfaceVariant)
}

@Composable
private fun ThemePage(settings: AppSettings, onTheme: (ThemeId) -> Unit) {
    val tokens = AppTheme.tokens
    val appearance = settings.appearance
    val dark = appearance.darkMode.isDark(isSystemInDarkTheme())
    PageText(stringResource(R.string.settings_onboarding_theme_body))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth > 560.dp) 4 else 3
        val gap = tokens.spacing.md
        val cardWidth = (maxWidth - gap * (columns - 1)) / columns
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            maxItemsInEachRow = columns,
        ) {
            ThemeCatalog.themes.forEach { info ->
                ThemePreviewCard(
                    themeId = info.id,
                    paletteId = appearance.paletteIdFor(info.id),
                    dark = dark,
                    selected = info.id == appearance.themeId,
                    onClick = { onTheme(info.id) },
                    width = cardWidth,
                )
            }
        }
    }
    val note = stringResource(R.string.settings_onboarding_theme_note)
    Text(note, style = tokens.typography.bodySmall.thaiSafe(note), color = tokens.colors.onSurfaceVariant)
}

@Composable
private fun PermissionsPage(items: List<HealthItem>, checking: Boolean, onAllow: (HealthItemId) -> Unit) {
    val tokens = AppTheme.tokens
    PageText(stringResource(R.string.settings_onboarding_permissions_body))
    if (items.isEmpty() && checking) AppLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
    items.forEach { item -> PermissionRow(item, onAllow) }
    val note = stringResource(R.string.settings_onboarding_permissions_note)
    Text(note, style = tokens.typography.bodySmall.thaiSafe(note), color = tokens.colors.onSurfaceVariant)
}

@Composable
private fun PermissionRow(item: HealthItem, onAllow: (HealthItemId) -> Unit) {
    val tokens = AppTheme.tokens
    val copy = HealthCopy.of(item.id)
    val granted = item.status == HealthStatus.OK || item.status == HealthStatus.NOT_APPLICABLE
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            StatusIcon(if (granted) StatusTone.GOOD else StatusTone.WARNING, contentDescription = null, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(tokens.spacing.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                val title = stringResource(copy.title)
                Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
                val status = stringResource(if (granted) R.string.settings_onboarding_allowed else R.string.settings_onboarding_not_allowed)
                Text(status, style = tokens.typography.labelLarge.thaiSafe(status), color = if (granted) readableAccent() else LocalContentColor.current)
                val why = stringResource(copy.why)
                Text(why, style = tokens.typography.bodyMedium.thaiSafe(why), color = LocalContentColor.current.copy(alpha = 0.85f))
            }
        }
        if (!granted && item.fixable) {
            Row(Modifier.fillMaxWidth().padding(top = tokens.spacing.sm), horizontalArrangement = Arrangement.End) {
                AppButton(text = stringResource(copy.actionLabel), onClick = { onAllow(item.id) }, size = AppButtonSize.Small)
            }
        }
    }
}

@Composable
private fun SamsungPage(onSetup: () -> Unit) {
    PageText(stringResource(R.string.settings_onboarding_samsung_body))
    InfoCard(
        title = stringResource(R.string.settings_samsung_title),
        body = stringResource(R.string.settings_onboarding_samsung_card),
        icon = AppIcons.Shield,
        variant = AppCardVariant.Emphasis,
    ) {
        AppButton(text = stringResource(R.string.settings_onboarding_samsung_action), onClick = onSetup, size = AppButtonSize.Small, modifier = Modifier.align(Alignment.End))
    }
    val later = stringResource(R.string.settings_onboarding_samsung_later)
    Text(later, style = AppTheme.typography.bodySmall.thaiSafe(later), color = AppTheme.colors.onSurfaceVariant)
}

@Composable
private fun WatchPage(onSetup: () -> Unit) {
    PageText(stringResource(R.string.settings_onboarding_watch_body))
    InfoCard(
        title = stringResource(R.string.settings_samsung_watch_title),
        body = stringResource(R.string.settings_samsung_watch_why),
        icon = AppIcons.Watch,
    ) {
        AppButton(
            text = stringResource(R.string.settings_onboarding_watch_action),
            onClick = onSetup,
            variant = AppButtonVariant.Secondary,
            size = AppButtonSize.Small,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

@Composable
private fun DonePage(permissions: List<HealthItem>) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        LeadingIcon(AppIcons.Celebration)
    }
    PageText(stringResource(R.string.settings_onboarding_done_body))
    val missing = permissions.size - OnboardingFlow.grantedCount(permissions)
    if (permissions.isNotEmpty() && missing > 0) {
        InfoCard(
            title = stringResource(R.string.settings_onboarding_done_missing_title),
            body = androidx.compose.ui.res.pluralStringResource(R.plurals.settings_onboarding_done_missing, missing, formatters.time.number(missing)),
            icon = AppIcons.Warning,
        )
    }
    val tip = stringResource(R.string.settings_onboarding_done_tip)
    Text(tip, style = tokens.typography.bodySmall.thaiSafe(tip), color = tokens.colors.onSurfaceVariant)
}

@Composable
private fun OnboardingBottomBar(page: Int, count: Int, finishing: Boolean, onBack: () -> Unit, onNext: () -> Unit, onFinish: () -> Unit) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val last = page >= count - 1
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = tokens.spacing.screen, vertical = tokens.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
    ) {
        val position = stringResource(R.string.settings_samsung_step_of, formatters.time.number(page + 1), formatters.time.number(count))
        Text(position, style = tokens.typography.labelMedium.thaiSafe(position), color = tokens.colors.onSurfaceVariant)
        AppLinearProgress(progress = (page + 1f) / count, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (page > 0) {
                AppButton(text = stringResource(R.string.settings_samsung_previous), onClick = onBack, variant = AppButtonVariant.Text, leadingIcon = AppIcons.ChevronLeft)
            }
            Spacer(Modifier.weight(1f))
            if (last) {
                AppButton(
                    text = stringResource(R.string.settings_onboarding_finish),
                    onClick = onFinish,
                    enabled = !finishing,
                    size = AppButtonSize.Large,
                    modifier = Modifier.testTag(SettingsTestTags.ONBOARDING_NEXT),
                )
            } else {
                AppButton(
                    text = stringResource(R.string.settings_samsung_next),
                    onClick = onNext,
                    trailingIcon = AppIcons.ChevronRight,
                    size = AppButtonSize.Large,
                    modifier = Modifier.testTag(SettingsTestTags.ONBOARDING_NEXT),
                )
            }
        }
    }
}
