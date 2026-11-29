package io.github.tweeter042.alarmclock.feature.sleep.calculator

import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.feature.sleep.calculator.FallAsleepMigration.Outcome
import io.github.tweeter042.alarmclock.feature.sleep.testing.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** The one-time move of the calculator's old fall-asleep preference into the settings. */
class FallAsleepMigrationTest {

    /** The old preference: [value] null = no key; [garbage] = a key that is not a number. */
    private class FakeLegacyStore(var value: Int? = null, var garbage: Boolean = false, var unlocked: Boolean = true) : LegacyFallAsleepStore {
        var deletes = 0
        override val isAvailable: Boolean get() = unlocked
        override fun exists(): Boolean = value != null || garbage
        override fun read(): Int? = if (garbage) null else value
        override fun delete() {
            deletes++
            value = null
            garbage = false
        }
    }

    private fun settings(fallAsleep: Int = BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES) =
        FakeSettingsRepository(AppSettings(bedtime = BedtimeSettings(fallAsleepMinutes = fallAsleep)))

    private fun FakeSettingsRepository.fallAsleep() = state.value.bedtime.fallAsleepMinutes

    @Test
    fun `the old value moves into the settings and the old preference is deleted`() = runTest {
        val settings = settings()
        val legacy = FakeLegacyStore(value = 25)
        assertEquals(Outcome.MOVED, FallAsleepMigration(settings, legacy, Dispatchers.Unconfined).run())
        assertEquals(25, settings.fallAsleep())
        assertFalse(legacy.exists())
        assertEquals(1, legacy.deletes)
    }

    @Test
    fun `it happens once`() = runTest {
        val settings = settings()
        val legacy = FakeLegacyStore(value = 25)
        val migration = FallAsleepMigration(settings, legacy, Dispatchers.Unconfined)
        migration.run()
        // The user picks another time; later runs find nothing and leave it alone.
        settings.update { it.copy(bedtime = it.bedtime.copy(fallAsleepMinutes = 10)) }
        assertEquals(Outcome.NOTHING, migration.run())
        assertEquals(10, settings.fallAsleep())
        assertEquals(1, legacy.deletes)
    }

    @Test
    fun `nothing to move on a new install`() = runTest {
        val settings = settings()
        val legacy = FakeLegacyStore()
        assertEquals(Outcome.NOTHING, FallAsleepMigration(settings, legacy, Dispatchers.Unconfined).run())
        assertEquals(BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES, settings.fallAsleep())
        assertEquals(0, legacy.deletes)
    }

    @Test
    fun `before the first unlock nothing happens and a later run moves it`() = runTest {
        val settings = settings()
        val legacy = FakeLegacyStore(value = 30, unlocked = false)
        val migration = FallAsleepMigration(settings, legacy, Dispatchers.Unconfined)
        assertEquals(Outcome.NOT_YET, migration.run())
        assertEquals(BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES, settings.fallAsleep())
        assertEquals(0, legacy.deletes)

        legacy.unlocked = true
        assertEquals(Outcome.MOVED, migration.run())
        assertEquals(30, settings.fallAsleep())
    }

    @Test
    fun `old values outside the valid range are clamped`() = runTest {
        val high = settings()
        FallAsleepMigration(high, FakeLegacyStore(value = 120), Dispatchers.Unconfined).run()
        assertEquals(BedtimeSettings.FALL_ASLEEP_MINUTES_RANGE.last, high.fallAsleep())
        val low = settings()
        FallAsleepMigration(low, FakeLegacyStore(value = -3), Dispatchers.Unconfined).run()
        assertEquals(0, low.fallAsleep())
    }

    @Test
    fun `a time the settings already hold wins over the old preference`() = runTest {
        // Only this build writes the settings field, so its value is newer than the old preference.
        val settings = settings(fallAsleep = 40)
        val legacy = FakeLegacyStore(value = 20)
        assertEquals(Outcome.SETTINGS_KEPT, FallAsleepMigration(settings, legacy, Dispatchers.Unconfined).run())
        assertEquals(40, settings.fallAsleep())
        assertFalse(legacy.exists())
    }

    @Test
    fun `an old value that is not a number is dropped`() = runTest {
        val settings = settings()
        val legacy = FakeLegacyStore(garbage = true)
        assertEquals(Outcome.DISCARDED, FallAsleepMigration(settings, legacy, Dispatchers.Unconfined).run())
        assertEquals(BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES, settings.fallAsleep())
        assertFalse(legacy.exists())
    }

    @Test
    fun `when the settings cannot be written the old value is kept for the next run`() = runTest {
        val settings = settings()
        var broken = true
        val flaky = object : io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository by settings {
            override suspend fun update(transform: (AppSettings) -> AppSettings) {
                if (broken) throw IOException("disk full")
                settings.update(transform)
            }
        }
        val legacy = FakeLegacyStore(value = 35)
        val migration = FallAsleepMigration(flaky, legacy, Dispatchers.Unconfined)
        assertNull(migration.runSafely())
        assertTrue(legacy.exists())
        assertEquals(0, legacy.deletes)

        broken = false
        assertEquals(Outcome.MOVED, migration.runSafely())
        assertEquals(35, settings.fallAsleep())
        assertFalse(legacy.exists())
    }
}
