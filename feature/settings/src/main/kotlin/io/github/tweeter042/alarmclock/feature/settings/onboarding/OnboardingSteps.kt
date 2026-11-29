package io.github.tweeter042.alarmclock.feature.settings.onboarding

import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.feature.settings.reliability.HealthScore

/** The pages of the first-run onboarding. */
enum class OnboardingStep {
    LANGUAGE,
    THEME,
    PERMISSIONS,
    /** Samsung phones only. */
    SAMSUNG,
    /** Optional. */
    WATCH,
    DONE,
}

/** Pure rules of the onboarding pager. */
object OnboardingFlow {

    /** The pages for this phone: the Samsung page only on Samsung devices. */
    fun steps(isSamsung: Boolean): List<OnboardingStep> =
        OnboardingStep.entries.filter { it != OnboardingStep.SAMSUNG || isSamsung }

    fun next(steps: List<OnboardingStep>, index: Int): Int = (index + 1).coerceAtMost(steps.lastIndex)

    fun previous(index: Int): Int = (index - 1).coerceAtLeast(0)

    fun isLast(steps: List<OnboardingStep>, index: Int): Boolean = index >= steps.lastIndex

    /** 0..1 for the progress indicator: the first page is 1/n, the last 1. */
    fun progress(steps: List<OnboardingStep>, index: Int): Float =
        if (steps.isEmpty()) 0f else (index.coerceIn(0, steps.lastIndex) + 1).toFloat() / steps.size

    /** The permission items of the permissions page that are fine. */
    fun grantedCount(items: List<HealthItem>): Int =
        items.count { it.id in HealthScore.ONBOARDING_ITEMS && (it.status == HealthStatus.OK || it.status == HealthStatus.NOT_APPLICABLE) }

    /** True when every permission of the permissions page is fine. */
    fun permissionsComplete(items: List<HealthItem>): Boolean = grantedCount(items) == HealthScore.ONBOARDING_ITEMS.size

    /** The permission items, in page order (missing ones are not checked yet). */
    fun permissionItems(items: List<HealthItem>): List<HealthItem> =
        HealthScore.ONBOARDING_ITEMS.mapNotNull { id -> items.firstOrNull { it.id == id } }
}
