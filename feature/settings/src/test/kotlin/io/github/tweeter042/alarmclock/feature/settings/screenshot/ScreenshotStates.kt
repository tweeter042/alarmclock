package io.github.tweeter042.alarmclock.feature.settings.screenshot

import io.github.tweeter042.alarmclock.core.model.engine.IntegrityReport
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.ReliabilitySettings
import io.github.tweeter042.alarmclock.core.model.theme.AppIconVariant
import io.github.tweeter042.alarmclock.feature.settings.about.AboutUiState
import io.github.tweeter042.alarmclock.feature.settings.appearance.AppearanceUiState
import io.github.tweeter042.alarmclock.feature.settings.appearance.ImportedFont
import io.github.tweeter042.alarmclock.feature.settings.hub.SettingsHubUiState
import io.github.tweeter042.alarmclock.feature.settings.onboarding.OnboardingFlow
import io.github.tweeter042.alarmclock.feature.settings.onboarding.OnboardingUiState
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthScore
import io.github.tweeter042.alarmclock.feature.settings.reliability.ReliabilityUiState
import io.github.tweeter042.alarmclock.feature.settings.samsung.SamsungSetupUiState
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleChangelog
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime

internal const val OUT = "build/screenshots-out"

/** Screen states shown in the screenshots (sample data). */
internal object ScreenshotStates {
    fun hub(settings: AppSettings) = SettingsHubUiState(
        settings = settings,
        health = HealthScore.of(SampleHealth.mixed),
        healthLoading = false,
        isSamsung = true,
        routineItems = 3,
    )

    fun appearance(settings: AppSettings) = AppearanceUiState(
        loaded = true,
        appearance = settings.appearance,
        imported = listOf(ImportedFont("custom:handwritten_notes.ttf", "Handwritten notes", 182_000)),
        icons = AppIconVariant.entries,
        currentIcon = AppIconVariant.DEFAULT,
    )

    fun reliability(settings: AppSettings) = ReliabilityUiState(
        loading = false,
        items = SampleHealth.mixed,
        summary = HealthScore.of(SampleHealth.mixed),
        checkedAt = TestTime.NOW_MILLIS - 2 * 60_000L,
        isSamsung = true,
        integrity = IntegrityReport(
            expected = 5,
            registered = 5,
            missingSourceIds = emptyList(),
            repaired = false,
            systemNextAlarmMatches = true,
            checkedAt = TestTime.NOW_MILLIS - 60_000L,
        ),
        reliability = settings.reliability.copy(lastTestOk = null),
    )

    fun samsung() = SamsungSetupUiState(items = SampleHealth.mixed.associateBy { it.id })

    fun about() = AboutUiState(
        icon = AppIconVariant.DEFAULT,
        current = SampleChangelog.entries.first(),
        entries = SampleChangelog.entries,
        entriesLoaded = true,
        showWhatsNewOnUpdate = true,
    )

    fun onboarding(settings: AppSettings) = OnboardingUiState(
        settings = settings,
        isSamsung = true,
        permissions = OnboardingFlow.permissionItems(SampleHealth.mixed),
    )

    val reliabilitySettings = ReliabilitySettings()
}
