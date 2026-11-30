package io.github.tweeter042.alarmclock.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.TestApplication
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.OpenAppTarget
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmEvent
import io.github.tweeter042.alarmclock.core.model.alarm.PreAlarmKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngineHooks
import io.github.tweeter042.alarmclock.core.model.service.BriefingComposer
import io.github.tweeter042.alarmclock.core.model.service.CalendarSource
import io.github.tweeter042.alarmclock.core.model.service.HolidayProvider
import io.github.tweeter042.alarmclock.core.model.service.MusicLauncher
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeConnection
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.core.model.service.WeatherProvider
import io.github.tweeter042.alarmclock.core.model.service.WearBridge
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.stub.NoOpBriefingComposer
import io.github.tweeter042.alarmclock.stub.NoOpCalendarSource
import io.github.tweeter042.alarmclock.stub.NoOpHolidayProvider
import io.github.tweeter042.alarmclock.stub.NoOpMusicLauncher
import io.github.tweeter042.alarmclock.stub.NoOpSmartHomeController
import io.github.tweeter042.alarmclock.stub.NoOpSpeaker
import io.github.tweeter042.alarmclock.stub.NoOpWearBridge
import io.github.tweeter042.alarmclock.stub.NoOpWeatherProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.lang.reflect.Modifier
import java.time.LocalDate

/** The engine's stand-ins for the integration members: created on first use, every member forwarded. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class)
class LazyIntegrationsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Counts how often the real member is created. */
    private class Counting<T : Any>(private val real: T) {
        var created = 0
        val create: () -> T = { created++; real }
    }

    @Test
    fun everyMemberOfEveryInterfaceIsForwarded() {
        // Also the members with a default body: without an override the stand-in would answer the
        // default instead of the real member (e.g. WearBridge.confirmsRinging = false).
        val standIns = mapOf(
            LazyEngineHooks::class.java to AlarmEngineHooks::class.java,
            LazySpeaker::class.java to Speaker::class.java,
            LazyBriefingComposer::class.java to BriefingComposer::class.java,
            LazyWeatherProvider::class.java to WeatherProvider::class.java,
            LazyHolidayProvider::class.java to HolidayProvider::class.java,
            LazyCalendarSource::class.java to CalendarSource::class.java,
            LazyWearBridge::class.java to WearBridge::class.java,
            LazyMusicLauncher::class.java to MusicLauncher::class.java,
            LazySmartHomeController::class.java to SmartHomeController::class.java,
        )
        standIns.forEach { (standIn, contract) ->
            assertTrue(contract.isAssignableFrom(standIn))
            val declared = standIn.declaredMethods.filterNot { it.isSynthetic || it.isBridge }
            // Members only: not the static helpers Kotlin generates for default suspend bodies.
            contract.methods.filterNot { Modifier.isStatic(it.modifiers) || it.isSynthetic }.forEach { method ->
                val forwarded = declared.any { it.name == method.name && it.parameterTypes.contentEquals(method.parameterTypes) }
                assertTrue("${standIn.simpleName} must override ${contract.simpleName}.${method.name}", forwarded)
            }
        }
    }

    @Test
    fun nothingIsCreatedBeforeTheFirstCall() = runTest {
        val speaker = Counting<Speaker>(NoOpSpeaker())
        val briefing = Counting<BriefingComposer>(NoOpBriefingComposer())
        val weather = Counting<WeatherProvider>(NoOpWeatherProvider())
        val holidays = Counting<HolidayProvider>(NoOpHolidayProvider())
        val calendar = Counting<CalendarSource>(NoOpCalendarSource())
        val wear = Counting<WearBridge>(NoOpWearBridge())
        val music = Counting<MusicLauncher>(NoOpMusicLauncher())
        val hooks = Counting<AlarmEngineHooks>(object : AlarmEngineHooks {})
        val smartHome = Counting<SmartHomeController>(NoOpSmartHomeController())

        val standIns = listOf(
            LazySpeaker(speaker.create), LazyBriefingComposer(briefing.create), LazyWeatherProvider(weather.create),
            LazyHolidayProvider(holidays.create), LazyCalendarSource(calendar.create), LazyWearBridge(wear.create),
            LazyMusicLauncher(music.create), LazyEngineHooks("Hooks", hooks.create), LazySmartHomeController(smartHome.create),
        )
        val counters = listOf(speaker, briefing, weather, holidays, calendar, wear, music, hooks, smartHome)
        assertTrue(counters.all { it.created == 0 })
        assertTrue(standIns.none { it.isCreated })

        // Two calls each: the real member is created by the first one only.
        repeat(2) {
            (standIns[0] as Speaker).isLanguageAvailable("th")
            (standIns[1] as BriefingComposer).compose(Alarm(), 0L, "en")
            (standIns[2] as WeatherProvider).cached()
            (standIns[3] as HolidayProvider).holidaysIn(2026)
            (standIns[4] as CalendarSource).hasPermission()
            (standIns[5] as WearBridge).refreshNodes()
            (standIns[6] as MusicLauncher).installedTargets()
            (standIns[7] as AlarmEngineHooks).onScheduleChanged(null, emptyList())
            (standIns[8] as SmartHomeController).isConfigured.first()
        }

        assertEquals(List(counters.size) { 1 }, counters.map { it.created })
        assertTrue(standIns.all { it.isCreated })
        assertSame(speaker.create(), standIns[0].delegate)
    }

    @Test
    fun theWatchBridgesOwnAnswersAreForwardedNotTheDefaults() = runTest {
        val real = object : WearBridge by NoOpWearBridge() {
            override val confirmsRinging: Boolean = true
            override fun watchRinging(): Flow<String> = flowOf("ring-7")
        }
        val bridge = LazyWearBridge { real }

        assertTrue(bridge.confirmsRinging)
        assertEquals("ring-7", bridge.watchRinging().first())
    }

    @Test
    fun theHealthCheckSeesTheRealSmartThingsAnswers() = runTest {
        // The checker reads needsUserAction from the very error the controller returned.
        val rejected = object : Exception("rejected"), LocalizedError {
            override val messageRes: Int = 0
            override val needsUserAction: Boolean = true
        }
        val real = object : SmartHomeController by NoOpSmartHomeController() {
            override val isConfigured: Flow<Boolean> = flowOf(true)
            override val connection: Flow<SmartHomeConnection> = flowOf(SmartHomeConnection.SIGN_IN_AGAIN)
            override suspend fun testConnection(): Result<Unit> = Result.failure(rejected)
        }
        val smartHome = LazySmartHomeController { real }

        assertTrue(smartHome.isConfigured.first())
        assertSame(rejected, smartHome.testConnection().exceptionOrNull())
        // Not the default, which knows only "configured".
        assertEquals(SmartHomeConnection.SIGN_IN_AGAIN, smartHome.connection.first())
    }

    @Test
    fun everyHookReachesTheRealHooks() = runTest {
        val calls = mutableListOf<String>()
        val real = object : AlarmEngineHooks {
            override suspend fun onPreAlarm(event: PreAlarmEvent, alarm: Alarm) { calls += "preAlarm" }
            override suspend fun onRingStarted(ring: ActiveRing) { calls += "started" }
            override suspend fun onRingUpdated(ring: ActiveRing) { calls += "updated" }
            override suspend fun onRingFinished(ring: ActiveRing, outcome: RingOutcome) { calls += "finished" }
            override suspend fun onScheduleChanged(next: NextAlarm?, alarms: List<Alarm>) { calls += "schedule" }
            override suspend fun onSunriseStopped(alarmId: Long, occurrenceAt: Long) { calls += "sunrise" }
        }
        val hooks = LazyEngineHooks("Hooks") { real }
        val ring = ActiveRing(ringId = "r", kind = RingKind.ALARM, sourceId = 1L, alarm = Alarm(id = 1L), occurrenceAt = 0L, startedAt = 0L)

        hooks.onPreAlarm(PreAlarmEvent(PreAlarmKind.UPCOMING_NOTICE, alarmId = 1L, occurrenceAt = 0L, triggerAt = 0L), Alarm(id = 1L))
        hooks.onRingStarted(ring)
        hooks.onRingUpdated(ring)
        hooks.onRingFinished(ring, RingOutcome.DISMISSED)
        hooks.onScheduleChanged(null, emptyList())
        hooks.onSunriseStopped(1L, 2L)

        assertEquals(listOf("preAlarm", "started", "updated", "finished", "schedule", "sunrise"), calls)
    }

    @Test
    fun aFailedCreationIsRetriedOnTheNextCall() = runTest {
        var attempts = 0
        val holidays = LazyHolidayProvider {
            attempts++
            if (attempts == 1) throw IllegalStateException("not yet") else NoOpHolidayProvider()
        }

        try {
            holidays.holidayDates(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
            fail("the creation failure reaches the caller")
        } catch (expected: IllegalStateException) {
            assertFalse(holidays.isCreated)
        }
        assertEquals(emptySet<LocalDate>(), holidays.holidayDates(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
        assertEquals(2, attempts)
        assertTrue(holidays.isCreated)
    }

    @Test
    fun musicCallsReachTheRealLauncher() {
        val launched = mutableListOf<OpenAppTarget>()
        val real = object : MusicLauncher by NoOpMusicLauncher() {
            override fun launch(context: Context, target: OpenAppTarget): Boolean = launched.add(target)
        }
        val target = OpenAppTarget(packageName = "com.spotify.music", label = "Spotify")

        assertTrue(LazyMusicLauncher { real }.launch(context, target))
        assertEquals(listOf(target), launched)
    }
}
