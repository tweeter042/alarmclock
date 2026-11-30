package io.github.tweeter042.alarmclock.feature.connected.sunrise

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.feature.connected.ConnectedNotifier
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.smartthings.LightReading
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/** Bedtime lights dim slowly (virtual time, fake SmartThings lights). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class LightDimmerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val start = 1_800_000_000_000L
    private val minute = 60_000L
    private val notice get() = shadowOf(manager).getNotification(ConnectedNotifier.failureId(ConnectedNotifier.Failure.BEDTIME_LIGHTS))

    @Before
    fun allowNotifications() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Lights as SmartThings reports them; setLevel changes them as a real light would. */
    private class FakeLights(vararg lights: Pair<String, LightReading>) : DimLightsBackend {
        val now = java.util.concurrent.ConcurrentHashMap(mapOf(*lights))
        val sent = CopyOnWriteArrayList<Pair<String, Int>>()
        var capabilities: Map<String, Set<String>> = emptyMap()
        var readError: Throwable? = null
        var setError: Throwable? = null
        override suspend fun isReady(): Boolean = true
        override suspend fun capabilitiesOf(deviceIds: List<String>): Map<String, Set<String>> =
            deviceIds.associateWith { capabilities[it] ?: setOf("switch", "switchLevel") }
        override suspend fun read(deviceIds: List<String>): Map<String, Result<LightReading>> =
            deviceIds.associateWith { id -> readError?.let { Result.failure(it) } ?: Result.success(now.getValue(id)) }
        override suspend fun setLevel(deviceIds: List<String>, percent: Int): Map<String, Throwable?> =
            deviceIds.associateWith { id ->
                setError ?: run {
                    sent += id to percent
                    now[id] = now.getValue(id).copy(levelPercent = percent)
                    null
                }
            }

        fun levelsSentTo(id: String): List<Int> = sent.filter { it.first == id }.map { it.second }
    }

    private fun TestScope.dimmer(lights: FakeLights) = LightDimmer(
        context = context,
        lights = lights,
        notifier = ConnectedNotifier(context),
        scope = backgroundScope,
        clock = { start + testScheduler.currentTime },
        // The in-process fallback runs the dim when the service cannot start.
        startService = { _, _ -> false },
    )

    private fun TestScope.runFor(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private val request = DimRequest(listOf("lamp", "ceiling", "desk"), percent = 10, minutes = 5)

    @Test
    fun `the lights that are on dim step by step to 10 percent, never brighter`() = runTest {
        val lights = FakeLights(
            "lamp" to LightReading(on = true, levelPercent = 80),
            "ceiling" to LightReading(on = true, levelPercent = 40),
            "desk" to LightReading(on = false, levelPercent = 60),
        )
        assertTrue(dimmer(lights).begin(request).isSuccess)
        runFor(30_000L)
        assertEquals("the first step", listOf(73), lights.levelsSentTo("lamp"))
        runFor(10 * minute)

        val lamp = lights.levelsSentTo("lamp")
        assertTrue(lamp.toString(), lamp.size >= 8)
        assertEquals(10, lamp.last())
        assertTrue(lamp.zipWithNext().all { (a, b) -> b < a })
        // The dimmer light waits until the ramp reaches its level, then follows it down.
        val ceiling = lights.levelsSentTo("ceiling")
        assertTrue(ceiling.toString(), ceiling.first() < 40 && ceiling.last() == 10)
        assertTrue(ceiling.zipWithNext().all { (a, b) -> b < a })
        // A light that is off stays off: not even a setLevel, which switches many bulbs on.
        assertTrue(lights.levelsSentTo("desk").isEmpty())
        assertNull(notice)
    }

    @Test
    fun `a light switched off or set by hand meanwhile is left alone`() = runTest {
        val lights = FakeLights("lamp" to LightReading(true, 90), "ceiling" to LightReading(true, 90))
        dimmer(lights).begin(request.copy(deviceIds = listOf("lamp", "ceiling")))
        runFor(90_000L)
        val sentBefore = lights.sent.size
        assertTrue(sentBefore >= 4)
        lights.now["lamp"] = lights.now.getValue("lamp").copy(on = false)
        lights.now["ceiling"] = LightReading(on = true, levelPercent = 100)
        runFor(10 * minute)
        assertEquals(sentBefore, lights.sent.size)
        assertEquals(100, lights.now.getValue("ceiling").levelPercent)
        assertNull(notice)
    }

    @Test
    fun `nothing is sent when no chosen light is on or brighter than the target`() = runTest {
        val lights = FakeLights("lamp" to LightReading(false, 80), "ceiling" to LightReading(true, 10), "desk" to LightReading(true, 5))
        dimmer(lights).begin(request)
        runFor(10 * minute)
        assertTrue(lights.sent.isEmpty())
        assertNull(notice)
    }

    @Test
    fun `lights that only switch on and off are not touched`() = runTest {
        val lights = FakeLights("lamp" to LightReading(true, 80), "plug" to LightReading(true, 100))
        lights.capabilities = mapOf("plug" to setOf("switch"))
        dimmer(lights).begin(request.copy(deviceIds = listOf("lamp", "plug")))
        runFor(10 * minute)
        assertTrue(lights.levelsSentTo("plug").isEmpty())
        assertEquals(10, lights.levelsSentTo("lamp").last())
    }

    @Test
    fun `SmartThings failing stops the dim and says so`() = runTest {
        val lights = FakeLights("lamp" to LightReading(true, 80))
        dimmer(lights).begin(request.copy(deviceIds = listOf("lamp")))
        runFor(30_000L)
        lights.setError = SmartThingsException(SmartThingsException.Kind.NETWORK)
        runFor(10 * minute)
        assertEquals(1, lights.sent.size)
        val shown = notice
        assertNotNull(shown)
        assertEquals(ConnectedNotifier.CHANNEL_SMART_HOME, shown!!.channelId)
        assertEquals(context.getString(R.string.conn_failure_bedtime_title), shadowOf(shown).contentTitle.toString())
    }

    @Test
    fun `rejected credentials stop the dim at once`() = runTest {
        val lights = FakeLights("lamp" to LightReading(true, 80))
        dimmer(lights).begin(request.copy(deviceIds = listOf("lamp")))
        runFor(30_000L)
        lights.readError = SmartThingsException(SmartThingsException.Kind.UNAUTHORIZED, 401)
        runFor(30_000L)
        assertNotNull(notice)
        lights.readError = null
        runFor(10 * minute)
        assertEquals(1, lights.sent.size)
    }

    @Test
    fun `lights that cannot be read at all are reported`() = runTest {
        val lights = FakeLights("lamp" to LightReading(true, 80))
        lights.readError = SmartThingsException(SmartThingsException.Kind.NETWORK)
        dimmer(lights).begin(request.copy(deviceIds = listOf("lamp")))
        runFor(minute)
        assertTrue(lights.sent.isEmpty())
        assertNotNull(notice)
    }

    @Test
    fun `stop leaves the lights where they are`() = runTest {
        val lights = FakeLights("lamp" to LightReading(true, 80))
        val dimmer = dimmer(lights)
        dimmer.begin(request.copy(deviceIds = listOf("lamp")))
        runFor(minute)
        val sent = lights.sent.size
        val level = lights.now.getValue("lamp").levelPercent
        dimmer.stop()
        runFor(10 * minute)
        assertEquals(sent, lights.sent.size)
        assertEquals(level, lights.now.getValue("lamp").levelPercent)
        assertNull(notice)
    }

    @Test
    fun `the service request survives the intent`() {
        val intent = android.content.Intent()
            .putExtra(DimLightsService.EXTRA_DEVICE_IDS, arrayOf("lamp", "lamp", " ", "ceiling"))
            .putExtra(DimLightsService.EXTRA_PERCENT, 10)
            .putExtra(DimLightsService.EXTRA_MINUTES, 5)
        assertEquals(DimRequest(listOf("lamp", "ceiling"), 10, 5), DimLightsService.requestOf(intent))
        assertNull(DimLightsService.requestOf(android.content.Intent()))
    }
}
