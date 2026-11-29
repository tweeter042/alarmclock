package io.github.tweeter042.alarmclock.widgets

import io.github.tweeter042.alarmclock.FakeSettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.DarkModePref
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetSettingsSyncTest {

    @Test
    fun refreshesOnlyWhenSomethingTheWidgetsShowChanges() = runTest {
        val settings = FakeSettingsRepository(AppSettings())
        var refreshes = 0
        WidgetSettingsSync.start(backgroundScope, settings) { refreshes++ }
        runCurrent()
        assertEquals("the value at start is skipped", 0, refreshes)

        settings.update { it.copy(appearance = it.appearance.copy(darkMode = DarkModePref.DARK)) }
        runCurrent()
        assertEquals(1, refreshes)

        settings.update { it.copy(region = it.region.copy(numerals = NumeralStyle.THAI)) }
        runCurrent()
        assertEquals(2, refreshes)

        settings.update { it.copy(accessibility = it.accessibility.copy(highContrast = true)) }
        runCurrent()
        assertEquals(3, refreshes)

        // Settings the widgets do not show.
        settings.update { it.copy(onboardingCompleted = true, showWhatsNewOnUpdate = false) }
        runCurrent()
        assertEquals(3, refreshes)
    }
}
