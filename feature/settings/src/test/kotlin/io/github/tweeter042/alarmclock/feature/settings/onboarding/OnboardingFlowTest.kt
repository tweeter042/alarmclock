package io.github.tweeter042.alarmclock.feature.settings.onboarding

import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingFlowTest {

    @Test
    fun samsungPhonesGetTheProtectionPage() {
        assertEquals(
            listOf(OnboardingStep.LANGUAGE, OnboardingStep.THEME, OnboardingStep.PERMISSIONS, OnboardingStep.SAMSUNG, OnboardingStep.WATCH, OnboardingStep.DONE),
            OnboardingFlow.steps(isSamsung = true),
        )
        assertEquals(
            listOf(OnboardingStep.LANGUAGE, OnboardingStep.THEME, OnboardingStep.PERMISSIONS, OnboardingStep.WATCH, OnboardingStep.DONE),
            OnboardingFlow.steps(isSamsung = false),
        )
    }

    @Test
    fun languageComesFirstAndDoneLast() {
        listOf(true, false).forEach { samsung ->
            val steps = OnboardingFlow.steps(samsung)
            assertEquals(OnboardingStep.LANGUAGE, steps.first())
            assertEquals(OnboardingStep.DONE, steps.last())
        }
    }

    @Test
    fun navigationStaysInsideThePager() {
        val steps = OnboardingFlow.steps(isSamsung = true)
        assertEquals(1, OnboardingFlow.next(steps, 0))
        assertEquals(steps.lastIndex, OnboardingFlow.next(steps, steps.lastIndex))
        assertEquals(0, OnboardingFlow.previous(0))
        assertEquals(2, OnboardingFlow.previous(3))
        assertFalse(OnboardingFlow.isLast(steps, 0))
        assertTrue(OnboardingFlow.isLast(steps, steps.lastIndex))
    }

    @Test
    fun progressGrowsToOne() {
        val steps = OnboardingFlow.steps(isSamsung = false)
        assertEquals(1f / steps.size, OnboardingFlow.progress(steps, 0), 0.0001f)
        assertEquals(1f, OnboardingFlow.progress(steps, steps.lastIndex), 0.0001f)
        assertEquals(1f, OnboardingFlow.progress(steps, 99), 0.0001f)
        assertEquals(0f, OnboardingFlow.progress(emptyList(), 0), 0.0001f)
    }

    @Test
    fun thePermissionPageShowsTheFourItemsInOrder() {
        val items = OnboardingFlow.permissionItems(SampleHealth.mixed)
        assertEquals(
            listOf(HealthItemId.NOTIFICATIONS, HealthItemId.FULL_SCREEN_INTENT, HealthItemId.EXACT_ALARMS, HealthItemId.BATTERY_UNRESTRICTED),
            items.map { it.id },
        )
        // Battery optimisation is still on in the sample.
        assertEquals(3, OnboardingFlow.grantedCount(items))
        assertFalse(OnboardingFlow.permissionsComplete(items))
        val all = items.map { it.copy(status = HealthStatus.OK) }
        assertTrue(OnboardingFlow.permissionsComplete(all))
    }
}
