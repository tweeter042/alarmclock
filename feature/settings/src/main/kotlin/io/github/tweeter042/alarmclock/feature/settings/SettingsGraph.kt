package io.github.tweeter042.alarmclock.feature.settings

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.dropUnlessResumed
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
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    composable<SettingsRoute> { SettingsHubRoute(onBack = back(navController), onNavigate = open) }
    composable<AppearanceRoute> { AppearanceScreenRoute(onBack = back(navController), onEditPalette = { id -> open(PaletteEditorRoute(id)) }) }
    composable<PaletteEditorRoute> { entry ->
        PaletteEditorScreenRoute(
            entry.toRoute<PaletteEditorRoute>().paletteId,
            onBack = back(navController),
            // Saved or deleted: close this editor, once (a second request finds it gone).
            onFinished = { if (navController.currentBackStackEntry?.id == entry.id) navController.popBackStack() },
        )
    }
    composable<LanguageRegionRoute> { LanguageRegionScreenRoute(onBack = back(navController)) }
    composable<AlarmDefaultsRoute> { AlarmDefaultsScreenRoute(onBack = back(navController)) }
    composable<ReliabilityRoute> {
        ReliabilityScreenRoute(
            onBack = back(navController),
            onOpenWatch = { open(WatchRoute) },
            onOpenSmartThings = { open(SmartThingsRoute) },
            onOpenSamsungSetup = { open(SamsungSetupRoute) },
        )
    }
    composable<SamsungSetupRoute> { SamsungSetupScreenRoute(onBack = back(navController), onOpenWatch = { open(WatchRoute) }) }
    composable<BackupRoute> { BackupScreenRoute(onBack = back(navController)) }
    composable<AccessibilityRoute> { AccessibilityScreenRoute(onBack = back(navController)) }
    composable<MorningRoutineSettingsRoute> { MorningRoutineRoute(onBack = back(navController)) }
    composable<IntegrationsRoute> { IntegrationsScreenRoute(onBack = back(navController), onNavigate = open) }
    composable<AboutRoute> {
        AboutScreenRoute(onBack = back(navController), onChangelog = { open(ChangelogRoute) }, onLicenses = { open(LicensesRoute) })
    }
    composable<ChangelogRoute> { ChangelogScreenRoute(onBack = back(navController)) }
    composable<LicensesRoute> { LicensesScreenRoute(onBack = back(navController)) }
    composable<OnboardingRoute> {
        OnboardingScreenRoute(onSamsungSetup = { open(SamsungSetupRoute) }, onWatchSetup = { open(WatchRoute) })
    }
}

/**
 * Back for the screen being composed: only while it is the resumed screen, so a double tap (or a
 * tap during the closing animation) leaves one screen, not two.
 */
@Composable
private fun back(navController: NavHostController): () -> Unit = dropUnlessResumed { navController.popBackStack() }
