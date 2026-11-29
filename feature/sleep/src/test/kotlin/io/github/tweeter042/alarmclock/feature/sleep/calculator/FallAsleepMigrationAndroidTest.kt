package io.github.tweeter042.alarmclock.feature.sleep.calculator

import android.content.Context
import android.content.Intent
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.feature.sleep.SleepDependencies
import io.github.tweeter042.alarmclock.feature.sleep.SleepServices
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.SleepBootReceiver
import io.github.tweeter042.alarmclock.feature.sleep.calculator.FallAsleepMigration.Outcome
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeAppGraph
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.sleep.testing.TestSleepApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** The move with the real SharedPreferences file older builds wrote, from every place that runs it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestSleepApplication::class)
class FallAsleepMigrationAndroidTest {
    private val app: TestSleepApplication = ApplicationProvider.getApplicationContext()
    private val file = File(app.dataDir, "shared_prefs/${PrefsLegacyFallAsleepStore.FILE}.xml")

    /** What the calculator of older builds saved. */
    private fun oldCalculatorSaved(minutes: Int) {
        val saved = app.getSharedPreferences(PrefsLegacyFallAsleepStore.FILE, Context.MODE_PRIVATE).edit()
            .putInt(PrefsLegacyFallAsleepStore.KEY, minutes)
            .commit()
        assertTrue(saved)
        assertTrue(file.exists())
    }

    private fun oldValueIsGone() {
        assertFalse(file.exists())
        assertFalse(app.getSharedPreferences(PrefsLegacyFallAsleepStore.FILE, Context.MODE_PRIVATE).contains(PrefsLegacyFallAsleepStore.KEY))
    }

    private fun setUnlocked(unlocked: Boolean) = shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(unlocked)

    @Test
    fun `moves what the old calculator saved into the settings and deletes its file`() = runBlocking {
        oldCalculatorSaved(20)
        val settings = FakeSettingsRepository()
        assertEquals(Outcome.MOVED, FallAsleepMigration.create(app, settings).run())
        assertEquals(20, settings.state.value.bedtime.fallAsleepMinutes)
        oldValueIsGone()
        // A second run (next app start) has nothing left to do.
        assertEquals(Outcome.NOTHING, FallAsleepMigration.create(app, settings).run())
    }

    @Test
    fun `a new install has nothing to move and gets no file`() = runBlocking {
        val settings = FakeSettingsRepository()
        assertEquals(Outcome.NOTHING, FallAsleepMigration.create(app, settings).run())
        assertEquals(BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES, settings.state.value.bedtime.fallAsleepMinutes)
        assertFalse(file.exists())
    }

    @Test
    fun `the old file is left alone until the first unlock`() = runBlocking {
        oldCalculatorSaved(45)
        val settings = FakeSettingsRepository()
        setUnlocked(false)
        assertEquals(Outcome.NOT_YET, FallAsleepMigration.create(app, settings).run())
        assertTrue(file.exists())
        assertEquals(BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES, settings.state.value.bedtime.fallAsleepMinutes)

        setUnlocked(true)
        assertEquals(Outcome.MOVED, FallAsleepMigration.create(app, settings).run())
        assertEquals(45, settings.state.value.bedtime.fallAsleepMinutes)
        oldValueIsGone()
    }

    @Test
    fun `the boot receiver moves it after the first unlock`() {
        oldCalculatorSaved(30)
        val settings = FakeSettingsRepository()
        app.graph = FakeAppGraph(settings = settings)
        SleepBootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        waitFor { settings.state.value.bedtime.fallAsleepMinutes == 30 && !file.exists() }
        assertEquals(30, settings.state.value.bedtime.fallAsleepMinutes)
        oldValueIsGone()
    }

    @Test
    fun `sleep services move it when the app starts`() {
        oldCalculatorSaved(5)
        val settings = FakeSettingsRepository()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        SleepServices(app, SleepDependencies(settings, FakeAppGraph().events, smartHome = { null }, engine = { null }), scope).start()
        waitFor { settings.state.value.bedtime.fallAsleepMinutes == 5 && !file.exists() }
        assertEquals(5, settings.state.value.bedtime.fallAsleepMinutes)
        oldValueIsGone()
        scope.cancel()
    }

    private fun waitFor(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
    }
}
