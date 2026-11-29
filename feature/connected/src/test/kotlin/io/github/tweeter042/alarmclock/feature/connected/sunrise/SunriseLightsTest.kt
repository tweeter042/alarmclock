package io.github.tweeter042.alarmclock.feature.connected.sunrise

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.SunriseConfig
import io.github.tweeter042.alarmclock.feature.connected.ConnectedNotifier
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/** "Stop sunrise": the light ramp of that occurrence stops where it is (virtual time, fake lights). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class SunriseLightsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val start = 1_800_000_000_000L
    private val minute = 60_000L
    private val occurrence = start + 10 * minute
    private val alarm = Alarm(
        id = 7,
        sunrise = SunriseConfig(enabled = true, useLights = true, lightDeviceIds = listOf("lamp"), durationMinutes = 10, maxBrightnessPercent = 80, warmToCool = false),
    )

    /** Lights that record every step (and would record an "off" if anything sent one). */
    private class FakeLights : SunriseLightsBackend {
        val steps = CopyOnWriteArrayList<SunriseStep>()

        /** When set, reading the capabilities waits for it (the ramp is "still starting"). */
        var capabilitiesGate: CompletableDeferred<Unit>? = null
        override suspend fun isReady(): Boolean = true
        override suspend fun capabilitiesOf(deviceIds: List<String>): Map<String, Set<String>> {
            capabilitiesGate?.await()
            return deviceIds.associateWith { setOf("switch", "switchLevel") }
        }
        override fun commander(deviceIds: List<String>, capabilities: Map<String, Set<String>>): LightCommander = LightCommander { step, _ ->
            steps += step
            StepResult(succeeded = deviceIds.size, failed = 0)
        }
    }

    private class Setup(val lights: FakeLights, val sunrise: SunriseLights, val engine: FakeAlarmEngine)

    /** Lets the ramp (a background coroutine, like in the app) run on for [millis] of virtual time. */
    private fun TestScope.runFor(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private fun TestScope.setup(serviceStarts: Boolean = false): Setup {
        val lights = FakeLights()
        val engine = FakeAlarmEngine().apply { occurrences = mapOf(7L to occurrence) }
        val sunrise = SunriseLights(
            context = context,
            lights = lights,
            alarms = FakeAlarmRepository(listOf(alarm)),
            engine = { engine },
            notifier = ConnectedNotifier(context),
            scope = backgroundScope,
            clock = { start + testScheduler.currentTime },
            // The in-process fallback runs the ramp when the service cannot start.
            startService = { _, _, _ -> serviceStarts },
        )
        return Setup(lights, sunrise, engine)
    }

    @Test
    fun `the ramp brightens the lights step by step until the alarm`() = runTest {
        val s = setup()
        s.sunrise.begin(alarm, occurrence)
        runFor(60 * minute)
        assertEquals(80, s.lights.steps.last().levelPercent)
        assertEquals(occurrence, s.lights.steps.last().at)
        assertTrue(s.lights.steps.size > 10)
    }

    @Test
    fun `stop sunrise stops the ramp at its current level and never resumes it`() = runTest {
        val s = setup()
        s.sunrise.begin(alarm, occurrence)
        runFor(3 * minute)
        val sent = s.lights.steps.size
        val level = s.lights.steps.last().levelPercent
        assertTrue("some steps ran", sent in 2..10)
        assertEquals(setOf(7L), s.sunrise.active.value)

        s.sunrise.stopOccurrence(7, occurrence)
        runCurrent()
        assertTrue(s.sunrise.active.value.isEmpty())
        runFor(60 * minute)
        // Nothing more was sent: no further brightening and no switching off.
        assertEquals(sent, s.lights.steps.size)
        assertEquals(level, s.lights.steps.last().levelPercent)

        // The engine never starts that sunrise again; even if SUNRISE_START came twice, it would not run.
        s.sunrise.begin(alarm, occurrence)
        runFor(60 * minute)
        assertEquals(sent, s.lights.steps.size)
    }

    @Test
    fun `stopping another occurrence leaves the running ramp alone`() = runTest {
        val s = setup()
        s.sunrise.begin(alarm, occurrence)
        runFor(2 * minute)
        s.sunrise.stopOccurrence(7, occurrence - 24 * 60 * minute)
        s.sunrise.stopOccurrence(8, occurrence)
        runFor(60 * minute)
        assertEquals(80, s.lights.steps.last().levelPercent)
    }

    @Test
    fun `a stop that comes while the ramp is still starting prevents it`() = runTest {
        val s = setup(serviceStarts = true)
        // The service runs the ramp; it is still reading the lights when the user stops the sunrise.
        s.lights.capabilitiesGate = CompletableDeferred()
        s.sunrise.begin(alarm, occurrence)
        val outcome = async { s.sunrise.run(7, occurrence) }
        runCurrent()
        s.sunrise.stopOccurrence(7, occurrence)
        s.lights.capabilitiesGate!!.complete(Unit)
        assertEquals(SunriseOutcome.NoLongerPending, outcome.await())
        assertTrue(s.lights.steps.isEmpty())
        assertTrue(s.sunrise.active.value.isEmpty())

        // A service started after the stop does not run it either.
        assertEquals(SunriseOutcome.NoLongerPending, s.sunrise.run(7, occurrence))
        assertTrue(s.lights.steps.isEmpty())
    }

    @Test
    fun `a stopped sunrise does not stop the next occurrence's`() = runTest {
        val s = setup()
        s.sunrise.begin(alarm, occurrence)
        runFor(2 * minute)
        s.sunrise.stopOccurrence(7, occurrence)
        runFor(60 * minute)
        val stoppedAt = s.lights.steps.size

        // Tomorrow's sunrise is a new occurrence: it runs.
        val tomorrow = occurrence + 24 * 60 * minute
        s.engine.occurrences = mapOf(7L to tomorrow)
        runFor(tomorrow - start - testScheduler.currentTime - 10 * minute)
        s.sunrise.begin(alarm, tomorrow)
        runFor(60 * minute)
        assertTrue(s.lights.steps.size > stoppedAt)
        assertEquals(tomorrow, s.lights.steps.last().at)
    }
}
