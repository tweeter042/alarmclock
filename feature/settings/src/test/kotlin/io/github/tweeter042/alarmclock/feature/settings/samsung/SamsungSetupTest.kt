package io.github.tweeter042.alarmclock.feature.settings.samsung

import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SamsungSetupTest {
    private val mixed = SampleHealth.mixed.associateBy { it.id }
    private val good = SampleHealth.allGood.associateBy { it.id }

    @Test
    fun theWizardCoversTheRequestedStepsInOrder() {
        assertEquals(
            listOf(
                SamsungStep.NOTIFICATIONS, SamsungStep.BATTERY, SamsungStep.NEVER_SLEEPING, SamsungStep.UNUSED_APPS_SLEEP,
                SamsungStep.PAUSE_WHEN_UNUSED, SamsungStep.RECENTS_LOCK, SamsungStep.WATCH, SamsungStep.AUTO_BLOCKER, SamsungStep.TEST_ALARM,
            ),
            SamsungSetup.steps,
        )
        assertTrue(SamsungStep.WATCH.optional)
        assertEquals(StepKind.INFO, SamsungStep.AUTO_BLOCKER.kind)
    }

    @Test
    fun automaticStepsAreDoneWhenAllTheirItemsAreFine() {
        assertTrue(SamsungSetup.isDone(SamsungStep.NOTIFICATIONS, mixed, emptySet()))
        assertFalse(SamsungSetup.isDone(SamsungStep.BATTERY, mixed, emptySet()))
        assertFalse(SamsungSetup.isDone(SamsungStep.PAUSE_WHEN_UNUSED, mixed, emptySet()))
        assertTrue(SamsungSetup.isDone(SamsungStep.PAUSE_WHEN_UNUSED, good, emptySet()))
    }

    @Test
    fun manualStepsNeedTheUsersConfirmation() {
        assertFalse(SamsungSetup.isDone(SamsungStep.NEVER_SLEEPING, mixed, emptySet()))
        assertTrue(SamsungSetup.isDone(SamsungStep.RECENTS_LOCK, mixed, emptySet()))
        val confirmed = mixed + (HealthItemId.SAMSUNG_NEVER_SLEEPING to mixed.getValue(HealthItemId.SAMSUNG_NEVER_SLEEPING).copy(status = HealthStatus.MANUAL_CONFIRMED))
        assertTrue(SamsungSetup.isDone(SamsungStep.NEVER_SLEEPING, confirmed, emptySet()))
    }

    @Test
    fun anItemThatIsNotCheckedYetIsNotDone() {
        assertFalse(SamsungSetup.isDone(SamsungStep.NOTIFICATIONS, emptyMap(), emptySet()))
        assertNull(SamsungSetup.pendingItem(SamsungStep.NOTIFICATIONS, emptyMap()))
    }

    @Test
    fun infoStepsAreDoneOnceRead() {
        assertFalse(SamsungSetup.isDone(SamsungStep.AUTO_BLOCKER, good, emptySet()))
        assertTrue(SamsungSetup.isDone(SamsungStep.AUTO_BLOCKER, good, setOf(SamsungStep.AUTO_BLOCKER)))
    }

    @Test
    fun openSettingTargetsTheFirstItemThatIsNotFine() {
        val notifications = mixed + (HealthItemId.FULL_SCREEN_INTENT to mixed.getValue(HealthItemId.FULL_SCREEN_INTENT).copy(status = HealthStatus.ERROR))
        assertEquals(HealthItemId.FULL_SCREEN_INTENT, SamsungSetup.pendingItem(SamsungStep.NOTIFICATIONS, notifications))
        assertEquals(HealthItemId.BATTERY_UNRESTRICTED, SamsungSetup.pendingItem(SamsungStep.BATTERY, mixed))
        assertNull(SamsungSetup.pendingItem(SamsungStep.BATTERY, good))
    }

    @Test
    fun progressAndWhereTheWizardOpens() {
        // mixed: notifications and recents done; battery not → opens at battery (index 1).
        assertEquals(1, SamsungSetup.firstOpenStep(mixed, emptySet()))
        assertEquals(2f / 9f, SamsungSetup.progress(mixed, emptySet()), 0.0001f)
        // Everything done except reading Auto Blocker.
        assertEquals(SamsungSetup.steps.indexOf(SamsungStep.AUTO_BLOCKER), SamsungSetup.firstOpenStep(good, emptySet()))
        assertEquals(SamsungSetup.steps.lastIndex, SamsungSetup.firstOpenStep(good, setOf(SamsungStep.AUTO_BLOCKER)))
        assertEquals(1f, SamsungSetup.progress(good, setOf(SamsungStep.AUTO_BLOCKER)), 0.0001f)
    }

    @Test
    fun theOptionalWatchStepCanBeSkipped() {
        val noWatch = good + (HealthItemId.WATCH_APP to good.getValue(HealthItemId.WATCH_APP).copy(status = HealthStatus.WARNING))
        assertFalse(SamsungSetup.isDone(SamsungStep.WATCH, noWatch, setOf(SamsungStep.AUTO_BLOCKER)))
        assertTrue(SamsungSetup.allRequiredDone(noWatch, setOf(SamsungStep.AUTO_BLOCKER)))
        assertFalse(SamsungSetup.allRequiredDone(mixed, setOf(SamsungStep.AUTO_BLOCKER)))
    }

    @Test
    fun everyStepHasCopy() {
        SamsungStep.entries.forEach { step ->
            val copy = SamsungStepCopy.of(step)
            assertTrue(step.name, copy.title != 0 && copy.why != 0 && copy.steps != 0 && copy.openLabel != 0)
        }
    }
}
