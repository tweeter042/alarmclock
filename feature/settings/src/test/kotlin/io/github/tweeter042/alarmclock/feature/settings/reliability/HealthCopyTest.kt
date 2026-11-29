package io.github.tweeter042.alarmclock.feature.settings.reliability

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.feature.settings.samsung.SamsungStep
import io.github.tweeter042.alarmclock.feature.settings.samsung.SamsungStepCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Locale

/** Every health item (and wizard step) has complete words in English and Thai. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HealthCopyTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val english = localized(Locale.ENGLISH)
    private val thai = localized(Locale.forLanguageTag("th"))

    private fun localized(locale: Locale): Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })

    private fun hasThai(text: String) = text.any { it in '฀'..'๿' }

    /** Product names read the same in both languages. */
    private val brandNames = setOf("Galaxy Watch", "SmartThings")

    private fun assertBoth(what: String, res: Int) {
        val en = english.getString(res)
        val th = thai.getString(res)
        assertTrue("$what: English is blank", en.isNotBlank())
        if (en in brandNames) {
            assertEquals(what, en, th)
            return
        }
        assertTrue("$what: Thai is not Thai: $th", hasThai(th))
        assertNotEquals("$what is not translated", en, th)
    }

    @Test
    fun everyHealthItemHasTitleStatesWhyAndAction() {
        HealthItemId.entries.forEach { id ->
            val copy = HealthCopy.of(id)
            assertBoth("$id title", copy.title)
            assertBoth("$id ok", copy.ok)
            assertBoth("$id problem", copy.problem)
            assertBoth("$id why", copy.why)
            assertBoth("$id action", copy.actionLabel)
            assertBoth("$id confirm", copy.confirmLabel)
            copy.failed?.let { assertBoth("$id failed", it) }
            HealthStatus.entries.forEach { status -> assertBoth("$id $status", copy.summaryFor(status)) }
        }
    }

    @Test
    fun okAndProblemTextsDiffer() {
        HealthItemId.entries.forEach { id ->
            val copy = HealthCopy.of(id)
            assertNotEquals("$id", english.getString(copy.ok), english.getString(copy.problem))
        }
    }

    @Test
    fun samsungSettingsThatAppsCannotReadComeWithSteps() {
        val manual = listOf(
            HealthItemId.SAMSUNG_NEVER_SLEEPING,
            HealthItemId.SAMSUNG_UNUSED_APPS_SLEEP,
            HealthItemId.SAMSUNG_AUTO_OPTIMIZATION,
            HealthItemId.SAMSUNG_RECENTS_LOCK,
        )
        manual.forEach { id ->
            val copy = HealthCopy.of(id)
            assertEquals("$id", HealthAction.CONFIRM_MANUAL, copy.action)
            val steps = requireNotNull(copy.steps) { "$id steps" }
            val en = english.resources.getStringArray(steps)
            val th = thai.resources.getStringArray(steps)
            assertTrue("$id has steps", en.size >= 2)
            assertEquals("$id Thai steps", en.size, th.size)
            assertTrue("$id Thai steps are Thai", th.all(::hasThai))
        }
    }

    @Test
    fun neverSleepingStepsFollowTheOneUiMenuPath() {
        val steps = english.resources.getStringArray(HealthCopy.of(HealthItemId.SAMSUNG_NEVER_SLEEPING).steps!!).joinToString(" ")
        listOf("Settings › Battery", "Background usage limits", "Never sleeping apps", "+").forEach { part ->
            assertTrue("missing '$part' in: $steps", steps.contains(part))
        }
        val thaiSteps = thai.resources.getStringArray(HealthCopy.of(HealthItemId.SAMSUNG_NEVER_SLEEPING).steps!!).joinToString(" ")
        // Thai keeps the English One UI names in brackets, for phones set to English.
        assertTrue(thaiSteps.contains("(Never sleeping apps)"))
    }

    @Test
    fun everyWizardStepHasThaiAndEnglishWords() {
        SamsungStep.entries.forEach { step ->
            val copy = SamsungStepCopy.of(step)
            assertBoth("$step title", copy.title)
            assertBoth("$step why", copy.why)
            assertBoth("$step open", copy.openLabel)
            val en = english.resources.getStringArray(copy.steps)
            val th = thai.resources.getStringArray(copy.steps)
            assertTrue("$step steps", en.isNotEmpty())
            assertEquals("$step Thai steps", en.size, th.size)
        }
    }

    @Test
    fun autoBlockerStepNamesTheRightMenu() {
        val steps = english.resources.getStringArray(SamsungStepCopy.of(SamsungStep.AUTO_BLOCKER).steps).joinToString(" ")
        assertTrue(steps.contains("Settings › Security and privacy › Auto Blocker"))
    }
}
