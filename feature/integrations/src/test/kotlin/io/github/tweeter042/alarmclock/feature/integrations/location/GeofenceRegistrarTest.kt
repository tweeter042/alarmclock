package io.github.tweeter042.alarmclock.feature.integrations.location

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Status
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.entity.LocationAlarm
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeClock
import io.github.tweeter042.alarmclock.feature.integrations.testing.FakeLocationAlarmRepository
import io.github.tweeter042.alarmclock.feature.integrations.testing.TestTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class FakeGeofenceApi : GeofenceApi {
    val registered = linkedMapOf<String, GeofenceSpec>()
    var failWith: Int? = null
    override suspend fun add(specs: List<GeofenceSpec>) {
        failWith?.let { throw ApiException(Status(it)) }
        specs.forEach { registered[it.requestId] = it }
    }
    override suspend fun remove(requestIds: List<String>) = requestIds.forEach { registered.remove(it) }
    override suspend fun removeAll() = registered.clear()
}

private class FakeEnvironment(var permitted: Boolean = true, var locationOn: Boolean = true) : GeofenceEnvironment {
    override fun canGeofence(): Boolean = permitted
    override fun isLocationEnabled(): Boolean = locationOn
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class GeofenceRegistrarTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val clock = FakeClock()
    private val api = FakeGeofenceApi()
    private val environment = FakeEnvironment()
    private val home = LocationAlarm(id = 1, label = "Leaving home", latitude = 13.70, longitude = 100.50, trigger = GeofenceTrigger.EXIT)
    private val station = LocationAlarm(id = 2, label = "Siam", latitude = 13.745, longitude = 100.534, radiusMeters = 300)
    private lateinit var repository: FakeLocationAlarmRepository
    private lateinit var state: LocationAlarmState
    private lateinit var registrar: GeofenceRegistrar

    @Before
    fun setUp() {
        repository = FakeLocationAlarmRepository(listOf(home, station))
        state = LocationAlarmState(context)
        registrar = GeofenceRegistrar(repository, api, environment, state, clock)
    }

    @Test
    fun `registers every enabled alarm and drops stale ones`() = runTest {
        val first = registrar.sync("test")
        assertEquals(GeofenceState.ACTIVE, first.state)
        assertEquals(2, first.registered)
        assertEquals(setOf("location-alarm-1", "location-alarm-2"), api.registered.keys)
        assertEquals(TestTime.NOW_MILLIS, state.status().updatedAt)

        repository.upsert(station.copy(enabled = false))
        registrar.sync("edited")
        assertEquals(setOf("location-alarm-1"), api.registered.keys)
        assertEquals(setOf("location-alarm-1"), state.registeredIds())
    }

    @Test
    fun `nothing to watch, missing permission and location off`() = runTest {
        registrar.sync("first")
        repository.rows.value = emptyList()
        assertEquals(GeofenceState.IDLE, registrar.sync("all deleted").state)
        assertTrue(api.registered.isEmpty())

        repository.rows.value = listOf(home)
        environment.permitted = false
        assertEquals(GeofenceState.NEEDS_PERMISSION, registrar.sync("revoked").state)

        environment.permitted = true
        environment.locationOn = false
        assertEquals(GeofenceState.LOCATION_OFF, registrar.sync("location off").state)
        assertEquals(GeofenceState.LOCATION_OFF, state.observeStatus().first().state)
    }

    @Test
    fun `play services errors are reported with their code`() = runTest {
        api.failWith = 1000
        val status = registrar.sync("test")
        assertEquals(GeofenceState.ERROR, status.state)
        assertEquals(1000, status.errorCode)
        assertEquals(1000, state.status().errorCode)
    }

    @Test
    fun `transitions ring through the engine once`() = runTest {
        val engine = FakeAlarmEngine()
        val trigger = LocationAlarmTrigger(repository, engine, state, clock)
        assertEquals(1, trigger.onTransition(GeofenceTrigger.ENTER, listOf("location-alarm-2", "location-alarm-2", "unknown")))
        val (kind, id, alarm) = engine.triggered.single()
        assertEquals(RingKind.LOCATION, kind)
        assertEquals(2L, id)
        assertEquals("Siam", alarm.label)
        assertFalse("one-shot alarm switched off", repository.get(2)!!.enabled)
        assertEquals(TestTime.NOW_MILLIS, state.lastRungAt(2))

        assertEquals("disabled now", 0, trigger.onTransition(GeofenceTrigger.ENTER, listOf("location-alarm-2")))
        assertEquals("home rings on exit only", 0, trigger.onTransition(GeofenceTrigger.ENTER, listOf("location-alarm-1")))
    }

    @Test
    fun `repeating alarms respect the window and the cooldown`() = runTest {
        repository.rows.value = listOf(home.copy(oneShot = false, activeFrom = AlarmTime(7, 0), activeTo = AlarmTime(9, 0)))
        val engine = FakeAlarmEngine()
        val trigger = LocationAlarmTrigger(repository, engine, state, clock)
        state.forget(1)
        assertEquals(1, trigger.onTransition(GeofenceTrigger.EXIT, listOf("location-alarm-1")))
        clock.advanceMinutes(5)
        assertEquals("cooldown", 0, trigger.onTransition(GeofenceTrigger.EXIT, listOf("location-alarm-1")))
        clock.advanceMinutes(10)
        assertEquals(1, trigger.onTransition(GeofenceTrigger.EXIT, listOf("location-alarm-1")))
        clock.advanceMinutes(120)
        assertEquals("09:25 is outside the window", 0, trigger.onTransition(GeofenceTrigger.EXIT, listOf("location-alarm-1")))
        assertTrue(repository.get(1)!!.enabled)
        assertEquals(2, engine.triggered.size)
        assertEquals(Alarm().sound, engine.triggered.first().third.sound)
    }
}
