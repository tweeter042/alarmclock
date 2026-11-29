package io.github.tweeter042.alarmclock.feature.settings.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.designsystem.component.AppBottomSheet
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.feature.settings.R
import io.github.tweeter042.alarmclock.feature.settings.SettingsTestTags
import io.github.tweeter042.alarmclock.feature.settings.ui.GroupDivider
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsGroup
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsScaffold

data class LicensesActions(
    val onBack: () -> Unit = {},
    val onFont: (FontLicense) -> Unit = {},
    val onLibrary: (LibraryNotice) -> Unit = {},
    val onText: (title: String, text: String) -> Unit = { _, _ -> },
)

/** About › Licences. */
@Composable
internal fun LicensesRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm = appViewModel { LicensesViewModel(LicenseAssets(context)) }
    val state by vm.state.collectAsStateWithLifecycle()
    val missing = stringResource(R.string.settings_licenses_text_missing)
    val resources = androidx.compose.ui.platform.LocalResources.current
    LicensesScreen(
        state = state,
        actions = LicensesActions(
            onBack = onBack,
            onFont = { font -> vm.open(font.familyName, font.assetPath, missing) },
            onLibrary = { library ->
                val title = resources.getString(library.name)
                val notice = library.license.notice
                if (notice != null) vm.showText(title, resources.getString(notice)) else vm.open(title, library.license.assetPath, missing)
            },
            onText = vm::showText,
        ),
    )
    state.open?.let { open -> LicenseTextSheet(open, onDismiss = vm::close) }
}

@Composable
internal fun LicensesScreen(state: LicensesUiState, actions: LicensesActions) {
    SettingsScaffold(
        title = stringResource(R.string.settings_licenses_title),
        onBack = actions.onBack,
        testTag = SettingsTestTags.LICENSES,
    ) {
        item(key = "intro") {
            Text(
                text = stringResource(R.string.settings_licenses_intro),
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = AppTheme.spacing.lg),
            )
        }
        item(key = "data") {
            val tones = stringResource(R.string.settings_licenses_tones)
            val tonesText = stringResource(R.string.settings_licenses_tones_text)
            val osm = stringResource(R.string.settings_licenses_osm)
            val osmText = stringResource(R.string.settings_licenses_osm_text)
            val weather = stringResource(R.string.settings_licenses_weather)
            val weatherText = stringResource(R.string.settings_licenses_weather_text)
            SettingsGroup(title = stringResource(R.string.settings_licenses_content)) {
                AppListItem(headline = tones, supporting = stringResource(R.string.settings_licenses_tones_summary), leadingIcon = AppIcons.Music, onClick = { actions.onText(tones, tonesText) })
                GroupDivider()
                AppListItem(headline = osm, supporting = stringResource(R.string.settings_licenses_osm_summary), leadingIcon = AppIcons.Location, onClick = { actions.onText(osm, osmText) })
                GroupDivider()
                AppListItem(headline = weather, supporting = stringResource(R.string.settings_licenses_weather_summary), leadingIcon = AppIcons.Cloud, onClick = { actions.onText(weather, weatherText) })
            }
        }
        item(key = "libraries") {
            SettingsGroup(title = stringResource(R.string.settings_licenses_libraries)) {
                LicenseCatalog.libraries.forEachIndexed { index, library ->
                    if (index > 0) GroupDivider()
                    AppListItem(
                        headline = stringResource(library.name),
                        supporting = stringResource(R.string.settings_licenses_library_summary, stringResource(library.description), library.license.spdx),
                        onClick = { actions.onLibrary(library) },
                    )
                }
            }
        }
        item(key = "fonts") {
            SettingsGroup(title = stringResource(R.string.settings_licenses_fonts), footer = stringResource(R.string.settings_licenses_fonts_footer)) {
                if (!state.loaded) LoadingState()
                state.fonts.forEachIndexed { index, font ->
                    if (index > 0) GroupDivider()
                    AppListItem(
                        headline = font.familyName,
                        supporting = listOfNotNull(font.license, font.copyright).joinToString("\n"),
                        leadingIcon = AppIcons.Font,
                        onClick = { actions.onFont(font) },
                    )
                }
            }
        }
    }
}

/** The full licence text (selectable). */
@Composable
private fun LicenseTextSheet(text: LicenseText, onDismiss: () -> Unit) {
    AppBottomSheet(onDismissRequest = onDismiss, title = text.title) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppTheme.spacing.xl, vertical = AppTheme.spacing.sm),
        ) {
            SelectionContainer {
                Text(text.text, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurface)
            }
        }
    }
}
