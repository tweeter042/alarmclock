package io.github.tweeter042.alarmclock.feature.settings.region

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.locale.AppLocales
import io.github.tweeter042.alarmclock.feature.settings.ui.SettingsFormViewModel

/** Switches the app language: mirrored into the settings, then Android recreates the screens. */
internal fun changeLanguage(context: android.content.Context, vm: SettingsFormViewModel, language: AppLanguage) {
    vm.update { it.copy(region = it.region.copy(language = language)) }
    AppLocales.setLanguage(context, language)
}

/** Settings › Language & region. */
@Composable
internal fun LanguageRegionRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val vm = appViewModel { g -> SettingsFormViewModel(g.settings) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val language = remember(context, configuration) { AppLocales.currentLanguage(context) }
    val current = settings
    if (current == null) {
        LoadingState()
        return
    }
    LanguageRegionScreen(
        region = current.region,
        language = language,
        onBack = onBack,
        onLanguage = { changeLanguage(context, vm, it) },
        onRegion = { region -> vm.update { it.copy(region = region) } },
    )
}
