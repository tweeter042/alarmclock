package io.github.tweeter042.alarmclock.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AboutRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AccessibilityRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AlarmDefaultsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.AppearanceRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.BackupRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.ChangelogRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.IntegrationsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.LanguageRegionRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.LicensesRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MorningRoutineSettingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.OnboardingRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.PaletteEditorRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.ReliabilityRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SamsungSetupRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SettingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.SmartThingsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.WatchRoute
import io.github.tweeter042.alarmclock.feature.settings.about.AboutRoute as AboutScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.about.ChangelogRoute as ChangelogScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.about.LicensesRoute as LicensesScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.accessibility.AccessibilityRoute as AccessibilityScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceRoute as AppearanceScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.appearance.PaletteEditorRoute as PaletteEditorScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.backup.BackupRoute as BackupScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.defaults.AlarmDefaultsRoute as AlarmDefaultsScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.hub.SettingsHubRoute
import io.github.tweeter042.alarmclock.feature.settings.integrations.IntegrationsRoute as IntegrationsScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.morning.MorningRoutineRoute
import io.github.tweeter042.alarmclock.feature.settings.onboarding.OnboardingRoute as OnboardingScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.region.LanguageRegionRoute as LanguageRegionScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.reliability.ReliabilityRoute as ReliabilityScreenRoute
import io.github.tweeter042.alarmclock.feature.settings.samsung.SamsungSetupRoute as SamsungSetupScreenRoute

/** Registers every destination owned by :feature:settings. Called from the app's NavHost. */
fun NavGraphBuilder.settingsGraph(navController: NavHostController) {
    val back: () -> Unit = { navController.popBackStack() }
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    composable<SettingsRoute> { SettingsHubRoute(onBack = back, onNavigate = open) }
    composable<AppearanceRoute> { AppearanceScreenRoute(onBack = back, onEditPalette = { id -> open(PaletteEditorRoute(id)) }) }
    composable<PaletteEditorRoute> { entry -> PaletteEditorScreenRoute(entry.toRoute<PaletteEditorRoute>().paletteId, onBack = back) }
    composable<LanguageRegionRoute> { LanguageRegionScreenRoute(onBack = back) }
    composable<AlarmDefaultsRoute> { AlarmDefaultsScreenRoute(onBack = back) }
    composable<ReliabilityRoute> {
        ReliabilityScreenRoute(
            onBack = back,
            onOpenWatch = { open(WatchRoute) },
            onOpenSmartThings = { open(SmartThingsRoute) },
            onOpenSamsungSetup = { open(SamsungSetupRoute) },
        )
    }
    composable<SamsungSetupRoute> { SamsungSetupScreenRoute(onBack = back, onOpenWatch = { open(WatchRoute) }) }
    composable<BackupRoute> { BackupScreenRoute(onBack = back) }
    composable<AccessibilityRoute> { AccessibilityScreenRoute(onBack = back) }
    composable<MorningRoutineSettingsRoute> { MorningRoutineRoute(onBack = back) }
    composable<IntegrationsRoute> { IntegrationsScreenRoute(onBack = back, onNavigate = open) }
    composable<AboutRoute> {
        AboutScreenRoute(onBack = back, onChangelog = { open(ChangelogRoute) }, onLicenses = { open(LicensesRoute) })
    }
    composable<ChangelogRoute> { ChangelogScreenRoute(onBack = back) }
    composable<LicensesRoute> { LicensesScreenRoute(onBack = back) }
    composable<OnboardingRoute> {
        OnboardingScreenRoute(onSamsungSetup = { open(SamsungSetupRoute) }, onWatchSetup = { open(WatchRoute) })
    }
}
