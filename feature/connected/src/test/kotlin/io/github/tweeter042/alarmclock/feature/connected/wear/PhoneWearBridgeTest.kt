package io.github.tweeter042.alarmclock.feature.connected.wear

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.alarm.WatchConfig
import io.github.tweeter042.alarmclock.core.model.alarm.WatchRingMode
import io.github.tweeter042.alarmclock.core.model.service.WearNode
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppLanguage
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.model.settings.TimeFormatPref
import io.github.tweeter042.alarmclock.core.model.settings.WatchSettings
import io.github.tweeter042.alarmclock.core.model.theme.PaletteColors
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmEngine
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeAlarmRepository
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeEventLog
import io.github.tweeter042.alarmclock.feature.connected.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.shared.wear.WearAlarmsPayload
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.shared.wear.WearCodec
import io.github.tweeter042.alarmclock.shared.wear.WearPaths
import io.github.tweeter042.alarmclock.shared.wear.WearRingPayload
import io.github.tweeter042.alarmclock.shared.wear.WearRingSnoozed
import io.github.tweeter042.alarmclock.shared.wear.WearRingStopped
import io.github.tweeter042.alarmclock.shared.wear.WearSmartWakeRequest
import io.github.tweeter042.alarmclock.shared.wear.WearTestVibration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.CopyOnWriteArrayList

/** The phone side of the watch bridge against a fake Data Layer, with the real repeat summaries (EN/TH). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PhoneWearBridgeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("Asia/Bangkok")
    private val now = ZonedDateTime.of(2026, 11, 29, 22, 30, 0, 0, zone).toInstant().toEpochMilli()

    private class FakeDataLayer(var watches: List<WearNode> = listOf(WearNode("node-1", "Galaxy Watch5", nearby = true))) : WearDataLayer {
        val data = LinkedHashMap<String, ByteArray>()
        val puts = CopyOnWriteArrayList<String>()
        val deletes = CopyOnWriteArrayList<String>()
        val messages = CopyOnWriteArrayList<Triple<String, String, ByteArray>>()
        override suspend fun watchNodes(): List<WearNode> = watches
        override suspend fun connectedNodes(): List<WearNode> = watches + WearNode("node-2", "Galaxy Buds", nearby = true)
        override suspend fun putData(path: String, data: ByteArray) {
            puts += path
            this.data[path] = data
        }
        override suspend fun deleteData(path: String) {
            deletes += path
            data.remove(path)
        }
        override suspend fun sendMessage(nodeId: String, path: String, data: ByteArray) {
            messages += Triple(nodeId, path, data)
        }
        override fun watchChanges(): Flow<Unit> = emptyFlow()
    }

    private val work = Alarm(id = 1, time = AlarmTime(6, 30), label = "Work", repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS))
    private val weekend = Alarm(id = 2, time = AlarmTime(9, 0), label = "Weekend", repeat = RepeatRule.Weekly(IsoDays.WEEKEND), watch = WatchConfig(WatchRingMode.PHONE_ONLY))

    private class Setup(val bridge: PhoneWearBridge, val layer: FakeDataLayer, val settings: FakeSettingsRepository, val engine: FakeAlarmEngine)

    private fun setup(settings: AppSettings = AppSettings(region = RegionSettings(timeFormat = TimeFormatPref.H24))): Setup {
        val layer = FakeDataLayer()
        val repo = FakeSettingsRepository(settings)
        val alarms = FakeAlarmRepository(listOf(work, weekend))
        val engine = FakeAlarmEngine()
        val payloads = WearPayloadBuilder(context, repo, alarms, FakeEventLog(), { _, _ -> emptySet() }, { engine }, clock = { now }, zone = { zone })
        val palette: (ThemeId, String, Boolean) -> PaletteColors = { theme, id, dark ->
            ThemeCatalog.palette(theme, id).let { if (dark) it.dark else it.light }
        }
        val bridge = PhoneWearBridge(layer, repo, payloads, palette, MemoryWearSyncStore(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), clock = { now }, engine = { engine })
        return Setup(bridge, layer, repo, engine)
    }

    private fun alarmsPayload(layer: FakeDataLayer) = WearCodec.decode(WearAlarmsPayload.serializer(), layer.data.getValue(WearPaths.ALARMS))

    @Test
    fun `alarms go to the ALARMS data item with occurrences and repeat summaries in English and Thai`() = runBlocking {
        val s = setup()
        s.bridge.syncAlarms(listOf(work, weekend), next = null)

        val payload = alarmsPayload(s.layer)
        assertTrue(payload.use24h)
        assertEquals("en", payload.language)
        val wearWork = payload.alarms.first { it.id == 1L }
        assertEquals("Weekdays", wearWork.repeatSummaryEn)
        assertEquals("วันทำงาน", wearWork.repeatSummaryTh)
        assertEquals(ZonedDateTime.of(LocalDate.of(2026, 11, 30).atTime(6, 30), zone).toInstant().toEpochMilli(), wearWork.nextOccurrenceAt)
        val wearWeekend = payload.alarms.first { it.id == 2L }
        assertEquals("Weekends", wearWeekend.repeatSummaryEn)
        assertEquals(WatchRingMode.PHONE_ONLY, wearWeekend.watchMode)
        // A week of occurrences for the watch to ring on its own: Mon–Fri, then Mon and Tue.
        assertEquals(listOf(30, 1, 2, 3, 4, 7, 8), wearWork.upcomingOccurrences.map { Instant.ofEpochMilli(it).atZone(zone).dayOfMonth })
        assertEquals(wearWork.nextOccurrenceAt, wearWork.upcomingOccurrences.first())
    }

    @Test
    fun `occurrences the engine holds a ring for are left out`() = runBlocking {
        val s = setup()
        val monday = ZonedDateTime.of(LocalDate.of(2026, 11, 30).atTime(6, 30), zone).toInstant().toEpochMilli()
        // Rung early (smart wake) and snoozed: the watch must not ring Monday again at 06:30.
        val early = ActiveRing("ring-1", RingKind.ALARM, 1, work, occurrenceAt = monday, startedAt = now, state = RingState.SNOOZED, snoozedUntil = now + 300_000L)
        s.engine.allRings.value = listOf(early)
        s.bridge.syncAlarms(listOf(work), next = null)
        val wearWork = alarmsPayload(s.layer).alarms.single()
        assertFalse(monday in wearWork.upcomingOccurrences)
        assertEquals(ZonedDateTime.of(LocalDate.of(2026, 12, 1).atTime(6, 30), zone).toInstant().toEpochMilli(), wearWork.nextOccurrenceAt)
    }

    @Test
    fun `an unchanged schedule is not pushed again, a forced sync is`() = runBlocking {
        val s = setup()
        s.bridge.syncAlarms(listOf(work), null)
        s.bridge.syncAlarms(listOf(work), null)
        assertEquals(1, s.layer.puts.count { it == WearPaths.ALARMS })
        s.bridge.syncAlarms(listOf(work.copy(label = "Office")), null)
        assertEquals(2, s.layer.puts.count { it == WearPaths.ALARMS })
        s.bridge.pushAlarms(null, null, force = true)
        assertEquals(3, s.layer.puts.count { it == WearPaths.ALARMS })
        assertTrue(s.bridge.status.value.lastSyncAt == now)
    }

    @Test
    fun `a new app language or 12-24 h setting reaches the watch without waiting for a reschedule`() = runBlocking {
        val s = setup()
        // Unconfined: start() returns with every collector subscribed (the first settings value seen).
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            WearSync(s.bridge, s.settings, scope) { emptyFlow() }.start()
            s.bridge.syncAlarms(listOf(work, weekend), next = null)
            assertEquals("en", alarmsPayload(s.layer).language)
            assertTrue(alarmsPayload(s.layer).use24h)

            // Nothing reschedules for these settings: the watch would stay English and 24 h for a day.
            s.settings.update { it.copy(region = it.region.copy(language = AppLanguage.THAI, timeFormat = TimeFormatPref.H12)) }
            withTimeout(10_000L) { while (runCatching { alarmsPayload(s.layer).language }.getOrNull() != "th") delay(20L) }
            assertFalse(alarmsPayload(s.layer).use24h)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `sync off removes the alarms from the watch and sends no ring messages`() = runBlocking {
        val s = setup(AppSettings(watch = WatchSettings(syncEnabled = false)))
        s.bridge.syncAlarms(listOf(work), null)
        assertEquals(listOf(WearPaths.ALARMS), s.layer.deletes.toList())
        assertTrue(s.layer.puts.isEmpty())
        s.bridge.ringStarted(ActiveRing("ring-1", RingKind.ALARM, 1, work, occurrenceAt = now, startedAt = now))
        assertTrue(s.layer.messages.isEmpty())
    }

    @Test
    fun `ring started, snoozed and stopped reach every watch with the app`() = runBlocking {
        val s = setup()
        s.layer.watches = listOf(WearNode("a", "Watch A", true), WearNode("b", "Watch B", false))
        val ring = ActiveRing("ring-1", RingKind.ALARM, 1, work, occurrenceAt = now, startedAt = now)

        s.bridge.ringStarted(ring)
        s.bridge.ringSnoozed(ring.copy(state = RingState.SNOOZED, snoozedUntil = now + 300_000L, snoozeCount = 1))
        s.bridge.ringStopped(ring, RingOutcome.DISMISSED)

        val paths = s.layer.messages.map { it.second }
        assertEquals(
            listOf(WearPaths.MSG_RING_STARTED, WearPaths.MSG_RING_STARTED, WearPaths.MSG_RING_SNOOZED, WearPaths.MSG_RING_SNOOZED, WearPaths.MSG_RING_STOPPED, WearPaths.MSG_RING_STOPPED),
            paths,
        )
        assertEquals(setOf("a", "b"), s.layer.messages.map { it.first }.toSet())
        val started = WearCodec.decode(WearRingPayload.serializer(), s.layer.messages[0].third)
        assertEquals("ring-1", started.ringId)
        assertEquals(1L, started.alarmId)
        val snoozed = WearCodec.decode(WearRingSnoozed.serializer(), s.layer.messages[2].third)
        assertEquals(now + 300_000L, snoozed.until)
        val stopped = WearCodec.decode(WearRingStopped.serializer(), s.layer.messages[4].third)
        assertEquals(RingOutcome.DISMISSED, stopped.outcome)
        assertEquals(now, stopped.occurrenceAt)
    }

    @Test
    fun `phone-only alarms leave the watch quiet`() = runBlocking {
        val s = setup()
        s.bridge.ringStarted(ActiveRing("ring-2", RingKind.ALARM, 2, weekend, occurrenceAt = now, startedAt = now))
        assertTrue(s.layer.messages.isEmpty())
    }

    @Test
    fun `the plain WearBridge calls remember the ring from ringStarted`() = runBlocking {
        val s = setup()
        s.bridge.ringStarted(ActiveRing("ring-1", RingKind.ALARM, 1, work, occurrenceAt = now, startedAt = now))
        s.bridge.ringStopped("ring-1", RingOutcome.AUTO_DISMISSED)
        val stopped = WearCodec.decode(WearRingStopped.serializer(), s.layer.messages.last().third)
        assertEquals(1L, stopped.alarmId)
        assertEquals(now, stopped.occurrenceAt)
        assertEquals(RingOutcome.AUTO_DISMISSED, stopped.outcome)
    }

    @Test
    fun `smart wake start is a message with the window`() = runBlocking {
        val s = setup()
        s.bridge.startSmartWake(alarmId = 1, occurrenceAt = now + 1_800_000L, windowStartAt = now)
        val request = WearCodec.decode(WearSmartWakeRequest.serializer(), s.layer.messages.single().third)
        assertEquals(WearSmartWakeRequest(1, now + 1_800_000L, now), request)
        assertEquals(WearPaths.MSG_SMART_WAKE_START, s.layer.messages.single().second)
    }

    @Test
    fun `appearance follows the phone, in the dark palette, or is removed`() = runBlocking {
        val s = setup()
        val palette = ThemeCatalog.theme(ThemeId.BRUTAL).defaultPaletteId
        s.bridge.syncAppearance(ThemeId.BRUTAL, palette, dark = true)
        val payload = WearCodec.decode(WearAppearancePayload.serializer(), s.layer.data.getValue(WearPaths.APPEARANCE))
        assertEquals(ThemeId.BRUTAL, payload.themeId)
        assertEquals(ThemeCatalog.palette(ThemeId.BRUTAL, palette).dark, payload.colors)
        // Same appearance again: not pushed.
        s.bridge.syncAppearance(ThemeId.BRUTAL, palette, dark = true)
        assertEquals(1, s.layer.puts.count { it == WearPaths.APPEARANCE })

        s.settings.update { it.copy(watch = it.watch.copy(themeFollowsPhone = false)) }
        s.bridge.syncAppearance(ThemeId.BRUTAL, palette, dark = true)
        assertEquals(listOf(WearPaths.APPEARANCE), s.layer.deletes.toList())
    }

    @Test
    fun `the test vibration is a test vibration message, not a ring, no watch is an error`() = runBlocking {
        val s = setup()
        val reached = s.bridge.testVibration("Test alarm")
        assertEquals(1, reached.getOrThrow())
        val message = s.layer.messages.single()
        assertEquals(WearPaths.MSG_TEST_VIBRATION, message.second)
        val payload = WearCodec.decode(WearTestVibration.serializer(), message.third)
        assertEquals("Test alarm", payload.label)
        assertEquals(now, payload.sentAt)
        assertTrue(payload.safeDurationMillis in 1_000L..WearTestVibration.MAX_DURATION_MILLIS)

        s.layer.watches = emptyList()
        assertTrue(s.bridge.testVibration("Test alarm").exceptionOrNull() is NoWatchException)
        // Nothing else was sent (no ring, no stop).
        assertEquals(1, s.layer.messages.size)
    }

    @Test
    fun `snooze and stop name the alarm and occurrence from the engine's rings after a restart`() = runBlocking {
        val s = setup()
        // The bridge never saw this ring start (the phone app restarted); the engine still holds it.
        s.engine.allRings.value = listOf(ActiveRing("ring-9", RingKind.ALARM, 1, work, occurrenceAt = now - 60_000L, startedAt = now - 60_000L, state = RingState.SNOOZED))
        s.bridge.ringSnoozed("ring-9", until = now + 300_000L)
        s.bridge.ringStopped("ring-9", RingOutcome.DISMISSED)
        val snoozed = WearCodec.decode(WearRingSnoozed.serializer(), s.layer.messages.first { it.second == WearPaths.MSG_RING_SNOOZED }.third)
        assertEquals(WearRingSnoozed("ring-9", 1L, now - 60_000L, now + 300_000L), snoozed)
        val stopped = WearCodec.decode(WearRingStopped.serializer(), s.layer.messages.first { it.second == WearPaths.MSG_RING_STOPPED }.third)
        assertEquals(WearRingStopped("ring-9", 1L, now - 60_000L, RingOutcome.DISMISSED), stopped)

        // A ring nobody knows any more still goes out by its id (the watch matches that first).
        s.bridge.ringStopped("gone", RingOutcome.CANCELLED)
        val unknown = WearCodec.decode(WearRingStopped.serializer(), s.layer.messages.last().third)
        assertEquals(WearRingStopped("gone", 0L, 0L, RingOutcome.CANCELLED), unknown)
    }

    @Test
    fun `the bridge confirms rings and hands the watch's reports to the engine as they arrive`() = runBlocking {
        val s = setup()
        assertTrue(s.bridge.confirmsRinging)
        val seen = CopyOnWriteArrayList<String>()
        val collector = launch(Dispatchers.Unconfined) { s.bridge.watchRinging().collect { seen += it } }
        s.bridge.watchReportedRinging("ring-1")
        s.bridge.watchReportedRinging("")
        s.bridge.watchReportedRinging("ring-1")
        withTimeout(1_000L) { while (seen.size < 2) delay(5L) }
        assertEquals(listOf("ring-1", "ring-1"), seen.toList())
        collector.cancel()
        // No replay: a report from before the engine listened does not confirm a later ring.
        s.bridge.watchReportedRinging("ring-2")
        val late = CopyOnWriteArrayList<String>()
        val second = launch(Dispatchers.Unconfined) { s.bridge.watchRinging().collect { late += it } }
        delay(50L)
        assertTrue(late.isEmpty())
        second.cancel()
    }

    @Test
    fun `status lists connected watches with and without the app`() = runBlocking {
        val s = setup()
        val status = s.bridge.refreshStatus()
        assertTrue(status.checked)
        assertEquals(listOf("node-1"), status.withApp.map { it.id })
        assertEquals(listOf("node-2"), status.withoutApp.map { it.id })
        assertEquals(listOf("node-1"), s.bridge.refreshNodes().map { it.id })
    }

    @Test
    fun `Thai summaries use Thai numerals when the user chose them, English keeps Arabic digits`() {
        val summaries = RepeatSummaries(context).forRegion(
            RegionSettings(language = AppLanguage.THAI, numerals = io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle.THAI),
            ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone),
        )
        val rotation = Alarm(id = 3, repeat = RepeatRule.Rotation(LocalDate.of(2026, 11, 25), listOf(true, true, true, true, false, false)))
        val summary = summaries(rotation)
        assertTrue(summary.en, summary.en.any { it in '0'..'9' })
        assertTrue(summary.th, summary.th.any { it in '๐'..'๙' })
        assertFalse(summary.th, summary.th.any { it in '0'..'9' })
    }
}
