package io.github.tweeter042.alarmclock.wear.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.shared.wear.WearAppearancePayload
import io.github.tweeter042.alarmclock.wear.Fixtures
import io.github.tweeter042.alarmclock.wear.clock.TimerLogic
import io.github.tweeter042.alarmclock.wear.ring.RingBook
import io.github.tweeter042.alarmclock.wear.ring.RingDecisions
import io.github.tweeter042.alarmclock.wear.ring.RingKey
import io.github.tweeter042.alarmclock.wear.ring.RingOrigin
import io.github.tweeter042.alarmclock.wear.ring.RingSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
// A plain Application: the app's own would start its graph (and DataStore) in the background.
@Config(sdk = [35], application = Application::class)
class WatchStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun fullState(): WatchState {
        val six = Fixtures.tomorrowAt(6, 30)
        val rings = RingDecisions.startLocal(RingBook(), RingKey.alarm(1L, six), RingOrigin.SCHEDULE, RingSpec("Work"), six).book
        return WatchState(
            alarms = Fixtures.payload(Fixtures.alarm(1L), Fixtures.alarm(2L, 7, 15, smartWake = true)),
            alarmsReceivedAt = Fixtures.NOW,
            appearance = WearAppearancePayload(ThemeId.NEON, "toxic", true, ThemeCatalog.palette(ThemeId.NEON, "toxic").dark),
            pendingToggles = listOf(PendingToggle(2L, false, Fixtures.NOW)),
            rings = rings,
            nap = LocalNap(20, Fixtures.NOW, Fixtures.NOW + 20 * 60_000L),
            timers = listOf(TimerLogic.create(1L, 300_000L, Fixtures.NOW)),
            phone = PhoneContact(reachable = true, checkedAt = Fixtures.NOW, phoneName = "Galaxy S24 Ultra"),
        )
    }

    @Test
    fun `the state survives a write and read in device-protected storage`() = runBlocking {
        val file = DataStoreWatchStore.file(context)
        file.delete()
        val store = DataStoreWatchStore(context, scope)
        val state = fullState()
        store.update { state }
        assertEquals(state, store.current())
        assertTrue(file.exists())
        assertTrue(file.absolutePath.contains("datastore"))
    }

    @Test
    fun `serializer round trip, blank and unknown fields`() = runBlocking {
        val state = fullState()
        val out = ByteArrayOutputStream()
        WatchStateSerializer.writeTo(state, out)
        assertEquals(state, WatchStateSerializer.readFrom(ByteArrayInputStream(out.toByteArray())))
        assertEquals(WatchState(), WatchStateSerializer.readFrom(ByteArrayInputStream(ByteArray(0))))
        val newer = """{"alarmsReceivedAt":5,"someFutureField":{"x":1}}"""
        assertEquals(5L, WatchStateSerializer.readFrom(ByteArrayInputStream(newer.encodeToByteArray())).alarmsReceivedAt)
    }

    @Test(expected = androidx.datastore.core.CorruptionException::class)
    fun `garbage is reported as corruption (the store then starts fresh)`() {
        runBlocking { WatchStateSerializer.readFrom(ByteArrayInputStream("{not json".encodeToByteArray())) }
    }
}
