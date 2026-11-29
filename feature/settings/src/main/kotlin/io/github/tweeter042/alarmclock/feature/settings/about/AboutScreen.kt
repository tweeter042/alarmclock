package io.github.tweeter042.alarmclock.feature.settings.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCard
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.LeadingIcon
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsNavRow
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.service.BuildInfo
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.appearance.LauncherIcon
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold
import io.github.tweeter042.alarmclock.feature.settings.ui.rememberSystemScreens
import io.github.tweeter042.alarmclock.feature.settings.ui.thaiSafe
import kotlinx.coroutines.launch

data class AboutActions(
    val onBack: () -> Unit = {},
    val onWhatsNew: () -> Unit = {},
    val onChangelog: () -> Unit = {},
    val onLicenses: () -> Unit = {},
    val onSourceCode: () -> Unit = {},
    val onShowWhatsNewChange: (Boolean) -> Unit = {},
)

/** Settings › About. */
@Composable
internal fun AboutRoute(onBack: () -> Unit, onChangelog: () -> Unit, onLicenses: () -> Unit) {
    val vm = appViewModel { g -> AboutViewModel(g.buildInfo, g.changelog, g.appIcons, g.settings) }
    val state by vm.state.collectAsStateWithLifecycle()
    var whatsNew by rememberSaveable { mutableStateOf(false) }
    val screens = rememberSystemScreens()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val noBrowser = stringResource(R.string.settings_about_no_browser)
    AboutScreen(
        state = state,
        buildInfo = vm.buildInfo,
        snackbarHostState = snackbar,
        actions = AboutActions(
            onBack = onBack,
            onWhatsNew = { whatsNew = true },
            onChangelog = onChangelog,
            onLicenses = onLicenses,
            onSourceCode = { if (!screens.openUrl(AboutLogic.SOURCE_URL)) scope.launch { snackbar.showSnackbar(noBrowser) } },
            onShowWhatsNewChange = vm::setShowWhatsNewOnUpdate,
        ),
    )
    val entry = state.current
    if (whatsNew && entry != null) {
        WhatsNewSheet(
            entry = entry,
            aiModelName = vm.buildInfo.aiModelName,
            onDismiss = { whatsNew = false },
            onSeeAll = {
                whatsNew = false
                onChangelog()
            },
        )
    }
}

@Composable
internal fun AboutScreen(state: AboutUiState, buildInfo: BuildInfo, actions: AboutActions, snackbarHostState: SnackbarHostState? = null) {
    val tokens = AppTheme.tokens
    val formatters = rememberUiFormatters()
    val zone = rememberZone()
    val built = remember(buildInfo.buildDate, zone) { AboutLogic.buildTime(buildInfo.buildDate, zone) }
    // The disclaimer uses the compact date ("28 Nov 2026" / "28 พ.ย. 2569"); the header the long one with the time.
    val buildDate = built?.let { formatters.time.dayMonth(it.toLocalDate()) } ?: buildInfo.buildDate
    val buildDateTime = built?.let {
        stringResource(R.string.settings_about_built_at, formatters.time.dateLong(it.toLocalDate()), formatters.time.time(it.toLocalTime()))
    } ?: buildDate
    val version = stringResource(R.string.settings_about_version_value, buildInfo.versionName, buildInfo.versionCode.toString())
    val model = buildInfo.aiModelName.ifBlank { stringResource(R.string.settings_about_model_not_specified) }
    SettingsScaffold(
        title = stringResource(R.string.settings_about_title),
        onBack = actions.onBack,
        snackbarHostState = snackbarHostState,
        testTag = SettingsTestTags.ABOUT,
    ) {
        item(key = "app") {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    LauncherIcon(state.icon, size = 88.dp)
                    Spacer(Modifier.height(tokens.spacing.md))
                    val name = stringResource(R.string.settings_app_name)
                    Text(name, style = tokens.typography.headlineSmall.thaiSafe(name), color = LocalContentColor.current, modifier = Modifier.semantics { heading() })
                    val versionLine = stringResource(R.string.settings_about_version, version)
                    Text(versionLine, style = tokens.typography.bodyLarge.thaiSafe(versionLine), color = LocalContentColor.current, textAlign = TextAlign.Center)
                    Text(buildDateTime, style = tokens.typography.bodyMedium.thaiSafe(buildDateTime), color = tokens.colors.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
        item(key = "ai") {
            AppCard(Modifier.fillMaxWidth(), variant = AppCardVariant.Emphasis) {
                Row(verticalAlignment = Alignment.Top) {
                    LeadingIcon(AppIcons.Sparkle)
                    Spacer(Modifier.width(tokens.spacing.lg))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                        val title = stringResource(R.string.settings_about_ai_title)
                        Text(title, style = tokens.typography.titleMedium.thaiSafe(title), color = LocalContentColor.current)
                        val text = stringResource(R.string.settings_about_ai_disclaimer, model, version, buildDate)
                        Text(text, style = tokens.typography.bodyMedium.thaiSafe(text), color = LocalContentColor.current)
                    }
                }
            }
        }
        item(key = "links") {
            SettingsGroup(title = null) {
                SettingsNavRow(
                    title = stringResource(R.string.settings_about_whats_new),
                    summary = state.current?.let { stringResource(R.string.settings_about_whats_new_summary, it.versionName) },
                    onClick = actions.onWhatsNew,
                    icon = AppIcons.NewReleases,
                    enabled = state.current != null,
                )
                GroupDivider()
                SettingsNavRow(title = stringResource(R.string.settings_changelog_title), onClick = actions.onChangelog, icon = AppIcons.History)
                GroupDivider()
                SettingsNavRow(title = stringResource(R.string.settings_licenses_title), summary = stringResource(R.string.settings_about_licenses_summary), onClick = actions.onLicenses, icon = AppIcons.Info)
                GroupDivider()
                SettingsNavRow(
                    title = stringResource(R.string.settings_about_source),
                    summary = stringResource(R.string.settings_about_source_url),
                    onClick = actions.onSourceCode,
                    icon = AppIcons.Link,
                )
            }
        }
        item(key = "whats_new_setting") {
            SettingsGroup(title = null) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_about_show_whats_new),
                    summary = stringResource(R.string.settings_about_show_whats_new_summary),
                    checked = state.showWhatsNewOnUpdate,
                    onCheckedChange = actions.onShowWhatsNewChange,
                    icon = AppIcons.Celebration,
                )
            }
        }
    }
}
