package io.github.tweeter042.alarmclock.feature.settings

import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId

/** Test tags of :feature:settings screens (the root list of each screen), for UI tests anywhere in the app. */
object SettingsTestTags {
    const val HUB = "settings_hub"
    const val APPEARANCE = "settings_appearance"
    const val PALETTE_EDITOR = "settings_palette_editor"
    const val LANGUAGE_REGION = "settings_language_region"
    const val ALARM_DEFAULTS = "settings_alarm_defaults"
    const val RELIABILITY = "settings_reliability"
    const val SAMSUNG_SETUP = "settings_samsung_setup"
    const val BACKUP = "settings_backup"
    const val ACCESSIBILITY = "settings_accessibility"
    const val MORNING_ROUTINE = "settings_morning_routine"
    const val INTEGRATIONS = "settings_integrations"
    const val ABOUT = "settings_about"
    const val CHANGELOG = "settings_changelog"
    const val LICENSES = "settings_licenses"
    const val ONBOARDING = "settings_onboarding"

    const val ONBOARDING_NEXT = "settings_onboarding_next"
    const val SAMSUNG_NEXT = "settings_samsung_next"
    const val TEST_ALARM_BUTTON = "settings_test_alarm"
    const val HEALTH_SCORE = "settings_health_score"

    fun healthItem(id: HealthItemId): String = "settings_health_${id.name.lowercase()}"
}
