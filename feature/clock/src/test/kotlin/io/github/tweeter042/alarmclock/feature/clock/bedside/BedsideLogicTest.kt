package io.github.tweeter042.alarmclock.feature.clock.bedside

import io.github.tweeter042.alarmclock.core.model.alarm.WeatherCondition
import io.github.tweeter042.alarmclock.core.model.service.WeatherSnapshot
import io.github.tweeter042.alarmclock.core.model.settings.TemperatureUnit
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeWeatherProvider
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.feature.clock.testing.MainDispatcherRule
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BedsideLogicTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val minute = 60_000L

    @Test
    fun burnInMovesEveryMinuteAndVisitsTheWholeGrid() {
        val start = 1_764_400_000_000L
        val spots = (0 until BurnInShift.spotCount).map { BurnInShift.fraction(start + it * minute) }
        assertEquals(BurnInShift.spotCount, spots.toSet().size)
        spots.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
        // Within one minute the spot does not change.
        assertEquals(BurnInShift.fraction(start - start % minute), BurnInShift.fraction(start - start % minute + 59_999))
        spots.forEach { (x, y) -> assertTrue(x in -1f..1f && y in -1f..1f) }
        // The cycle repeats.
        assertEquals(BurnInShift.fraction(start), BurnInShift.fraction(start + BurnInShift.spotCount * minute))
    }

    @Test
    fun brightnessIsClampedAndDimsTheContentAtTheLowEnd() {
        assertEquals(BedsideMath.MIN_BRIGHTNESS, BedsideMath.clampBrightness(0f))
        assertEquals(1f, BedsideMath.clampBrightness(3f))
        assertEquals(BedsideMath.DEFAULT_BRIGHTNESS, BedsideMath.clampBrightness(Float.NaN))
        assertTrue(BedsideMath.contentAlpha(0.01f) < BedsideMath.contentAlpha(0.5f))
        assertEquals(1f, BedsideMath.contentAlpha(1f), 0.0001f)
    }

    @Test
    fun onlyRecentWeatherIsShown() {
        val now = 2_000_000_000L
        val fresh = WeatherSnapshot(temperatureC = 27.6, condition = WeatherCondition.CLEAR, weatherCode = 0, fetchedAt = now - 3_600_000)
        assertEquals(fresh, BedsideMath.visibleWeather(fresh, enabled = true, now = now))
        assertNull(BedsideMath.visibleWeather(fresh, enabled = false, now = now))
        assertNull(BedsideMath.visibleWeather(fresh.copy(fetchedAt = now - 7 * 3_600_000), enabled = true, now = now))
        assertNull(BedsideMath.visibleWeather(null, enabled = true, now = now))
    }

    @Test
    fun temperaturesInTheUsersUnit() {
        assertEquals(28, BedsideMath.degrees(27.6, TemperatureUnit.CELSIUS))
        assertEquals(82, BedsideMath.degrees(27.6, TemperatureUnit.FAHRENHEIT))
        assertEquals(-4, BedsideMath.degrees(-20.0, TemperatureUnit.FAHRENHEIT))
    }

    @Test
    fun alarmsInTheNextDayShowAsAPlainTime() {
        val now = 1_000_000L
        assertTrue(BedsideMath.isWithinDay(now + 8 * 3_600_000, now))
        assertTrue(!BedsideMath.isWithinDay(now + 25 * 3_600_000, now))
        assertTrue(!BedsideMath.isWithinDay(now - 1, now))
    }

    @Test
    fun viewModelCombinesNextAlarmWeatherAndPreferences() = runTest {
        val engine = FakeAlarmEngine()
        val snapshot = WeatherSnapshot(temperatureC = 21.0, condition = WeatherCondition.RAIN, weatherCode = 61, fetchedAt = 1L)
        val weather = FakeWeatherProvider(snapshot)
        val prefs = InMemoryBedsidePreferences()
        val vm = BedsideViewModel(engine, weather, prefs)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        engine.next.value = NextAlarm(RingKind.ALARM, 3, triggerAt = 9_000_000L, label = "Work")
        vm.setBrightness(0.4f)
        vm.setRedTint(true)
        val state = vm.state.value
        assertEquals(9_000_000L, state.nextAlarm?.triggerAt)
        assertEquals(snapshot, state.weather)
        assertEquals(BedsidePrefs(brightness = 0.4f, redTint = true), state.prefs)
        // Out-of-range values never reach the window.
        vm.setBrightness(-1f)
        assertEquals(BedsideMath.MIN_BRIGHTNESS, vm.state.value.prefs.brightness)
    }
}
