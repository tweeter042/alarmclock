package io.github.tweeter042.alarmclock.core.alarm

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.alarm.reliability.DefaultReliabilityChecker
import io.github.tweeter042.alarmclock.core.alarm.testing.EngineTestRule
import io.github.tweeter042.alarmclock.core.alarm.testing.TestEngineApp
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.HealthItem
import io.github.tweeter042.alarmclock.core.model.engine.HealthItemId
import io.github.tweeter042.alarmclock.core.model.engine.HealthStatus
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * The SMARTTHINGS health item: nothing to report unless SmartThings is connected and switched on
 * for alarms; then one call to the API decides between OK, WARNING (no answer, offline) and ERROR
 * (credentials SmartThings no longer accepts: an expired personal token, a refused OAuth renewal).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestEngineApp::class)
class SmartThingsHealthTest {

    @get:Rule
    val rule = EngineTestRule()

    private val app get() = rule.app

    /** What SmartThingsException says about an expired token (feature:connected). */
    private class Rejected : Exception("SmartThings UNAUTHORIZED (HTTP 401)"), LocalizedError {
        override val messageRes: Int = 0
        override val needsUserAction: Boolean = true
    }

    private class FakeSmartHome(
        private val configured: suspend () -> Boolean = { true },
        private val testResult: suspend () -> Result<Unit> = { Result.success(Unit) },
    ) : SmartHomeController {
        var setupReads = 0
        var connectionTests = 0

        override val isConfigured: Flow<Boolean> get() = flow {
            setupReads++
            emit(configured())
        }

        override suspend fun testConnection(): Result<Unit> {
            connectionTests++
            return testResult()
        }

        override suspend fun devices(): Result<List<SmartDevice>> = Result.success(emptyList())
        override suspend fun scenes(): Result<List<SmartScene>> = Result.success(emptyList())
        override suspend fun runScene(sceneId: String): Result<Unit> = Result.success(Unit)
        override suspend fun setSwitch(deviceIds: List<String>, on: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun setLevel(deviceIds: List<String>, percent: Int): Result<Unit> = Result.success(Unit)
        override suspend fun setColorTemperature(deviceIds: List<String>, kelvin: Int): Result<Unit> = Result.success(Unit)
    }

    /** A watch that answers only once [answerAfter] is complete. */
    private class WaitingWatch(private val answerAfter: CompletableDeferred<Unit>) : WearBridge {
        override val nodes: Flow<List<WearNode>> = flowOf(emptyList())
        override suspend fun refreshNodes(): List<WearNode> {
            answerAfter.await()
            return listOf(WearNode("node", "Galaxy Watch5", nearby = true))
        }

        override suspend fun syncAlarms(alarms: List<Alarm>, next: NextAlarm?) = Unit
        override suspend fun syncAppearance(themeId: ThemeId, paletteId: String, dark: Boolean) = Unit
        override suspend fun ringStarted(ring: ActiveRing) = Unit
        override suspend fun ringSnoozed(ringId: String, until: Long) = Unit
        override suspend fun ringStopped(ringId: String, outcome: RingOutcome) = Unit
        override suspend fun startSmartWake(alarmId: Long, occurrenceAt: Long, windowStartAt: Long) = Unit
    }

    private fun smartThings(settings: SmartThingsSettings) = runBlocking {
        app.data.settings.update { it.copy(smartThings = settings) }
    }

    private fun checkAll(smartHome: SmartHomeController?, wear: WearBridge? = null): Map<HealthItemId, HealthItem> {
        rule.startEngine()
        val items = runBlocking { DefaultReliabilityChecker(app, app.data, app.alarmEngine, wear, smartHome).check() }
        assertEquals(HealthItemId.entries.toList(), items.map { it.id })
        return items.associateBy { it.id }
    }

    private fun check(smartHome: SmartHomeController?): HealthItem = checkAll(smartHome).getValue(HealthItemId.SMARTTHINGS)

    @Test
    fun nothingIsReportedOrCalledUntilSmartThingsIsSwitchedOnAndConnected() {
        assertEquals(HealthStatus.NOT_APPLICABLE, check(smartHome = null).status)

        // Never set up (or paused): SmartThings is not even asked.
        val off = FakeSmartHome()
        assertEquals(HealthStatus.NOT_APPLICABLE, check(off).status)
        assertEquals(0, off.setupReads)
        assertEquals(0, off.connectionTests)

        // Switched on, but no token on this phone (e.g. settings restored from a backup).
        smartThings(SmartThingsSettings(enabled = true))
        val noToken = FakeSmartHome(configured = { false })
        assertEquals(HealthStatus.NOT_APPLICABLE, check(noToken).status)
        assertEquals(0, noToken.connectionTests)
    }

    @Test
    fun aWorkingConnectionIsFineAndNeverRequired() {
        smartThings(SmartThingsSettings(enabled = true))
        val smartHome = FakeSmartHome()

        val item = check(smartHome)

        assertEquals(HealthStatus.OK, item.status)
        assertEquals(1, smartHome.connectionTests)
        assertFalse("alarms ring without SmartThings", item.required)
        // Fixed on the app's own SmartThings screen, not in Android's settings.
        assertFalse(item.fixable)
        assertEquals("mode=PERSONAL_TOKEN", item.detail)
    }

    @Test
    fun credentialsSmartThingsNoLongerAcceptsAreAnError() {
        // The morning after a personal token expired: the lights stay off, the check says why.
        smartThings(SmartThingsSettings(enabled = true))
        val expired = check(FakeSmartHome(testResult = { Result.failure(Rejected()) }))
        assertEquals(HealthStatus.ERROR, expired.status)
        assertEquals("SmartThings UNAUTHORIZED (HTTP 401); mode=PERSONAL_TOKEN", expired.detail)

        // A refused OAuth renewal, with the access token's expiry in the detail.
        smartThings(SmartThingsSettings(enabled = true, authMode = SmartThingsAuthMode.OAUTH, accessTokenExpiresAt = 1_800_000_000_000L))
        val signIn = check(FakeSmartHome(testResult = { Result.failure(Rejected()) }))
        assertEquals(HealthStatus.ERROR, signIn.status)
        assertTrue(signIn.detail.orEmpty(), signIn.detail.orEmpty().endsWith("mode=OAUTH expiresAt=1800000000000"))
    }

    @Test
    fun aConnectionThatMayRecoverIsAWarning() {
        smartThings(SmartThingsSettings(enabled = true))

        val offline = check(FakeSmartHome(testResult = { Result.failure(IOException("offline")) }))
        assertEquals(HealthStatus.WARNING, offline.status)
        assertEquals("offline; mode=PERSONAL_TOKEN", offline.detail)

        // A controller that throws instead of returning a failure costs only this item.
        val broken = check(FakeSmartHome(testResult = { throw IllegalStateException("bug") }))
        assertEquals(HealthStatus.WARNING, broken.status)
        assertEquals("check failed; mode=PERSONAL_TOKEN", broken.detail)
    }

    @Test
    fun theSmartThingsCallRunsWhileTheOtherItemsAreChecked() {
        // The watch comes before SmartThings in the list and answers only once SmartThings was
        // asked: one after the other, the watch item would time out.
        smartThings(SmartThingsSettings(enabled = true))
        val asked = CompletableDeferred<Unit>()
        val smartHome = FakeSmartHome(
            testResult = {
                asked.complete(Unit)
                Result.success(Unit)
            },
        )

        val items = checkAll(smartHome, WaitingWatch(answerAfter = asked))

        assertEquals(HealthStatus.OK, items.getValue(HealthItemId.WATCH_APP).status)
        assertEquals(HealthStatus.OK, items.getValue(HealthItemId.SMARTTHINGS).status)
    }

    @Test
    fun aSetupThatCannotBeReadIsAWarning() {
        smartThings(SmartThingsSettings(enabled = true))
        val smartHome = FakeSmartHome(configured = { awaitCancellation() })

        val item = check(smartHome)

        assertEquals(HealthStatus.WARNING, item.status)
        assertEquals("setup unreadable", item.detail)
        assertEquals(0, smartHome.connectionTests)
    }
}
