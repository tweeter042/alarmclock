package io.github.tweeter042.alarmclock.backup

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.FakeSettingsRepository
import io.github.tweeter042.alarmclock.R
import io.github.tweeter042.alarmclock.TestApplication
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import io.github.tweeter042.alarmclock.core.model.settings.HolidaySettings
import io.github.tweeter042.alarmclock.core.model.settings.ReliabilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * Android's backup (cloud backup, device transfer) brings back another install's device state
 * with the settings: the restore is marked by the backup agent and the next start resets it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class)
class RestoredDataTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun clearMark() {
        RestoredData.markFile(context).delete()
    }

    /** Settings as they come back from the old phone. */
    private val restored = AppSettings(
        appearance = AppearanceSettings(themeId = ThemeId.BRUTAL),
        alarmDefaults = Alarm(label = "Template"),
        reliability = ReliabilitySettings(
            manualChecks = mapOf("NEVER_SLEEPING_APPS" to true, "RECENTS_LOCK" to true),
            lastTestAt = 1_700_000_000_000,
            lastTestOk = true,
            rebootGraceMinutes = 30,
        ),
        holidays = HolidaySettings(builtInThai = false, calendarIds = listOf(7, 9), lastCalendarImportAt = 1_700_000_000_000),
        smartThings = SmartThingsSettings(enabled = true, accessTokenExpiresAt = 1_800_000_000_000, locationId = "home"),
        backup = BackupSettings(autoBackupEnabled = true, treeUri = "content://old/tree", intervalDays = 7, lastBackupAt = 1_700_000_000_000),
        onboardingCompleted = true,
        lastSeenVersionCode = 2,
    )

    @Test
    fun theOtherInstallsDeviceStateIsResetAndTheUsersChoicesStay() {
        val reset = restored.withoutDeviceState()
        // This phone's own: nothing confirmed, no test, no folder permission, no token, no calendars.
        assertEquals(emptyMap<String, Boolean>(), reset.reliability.manualChecks)
        assertNull(reset.reliability.lastTestAt)
        assertNull(reset.reliability.lastTestOk)
        assertEquals(emptyList<Long>(), reset.holidays.calendarIds)
        assertNull(reset.holidays.lastCalendarImportAt)
        assertNull(reset.smartThings.accessTokenExpiresAt)
        assertEquals(BackupSettings(intervalDays = 7), reset.backup)
        assertFalse("permissions and the Samsung protection are set up again", reset.onboardingCompleted)
        assertEquals(0, reset.lastSeenVersionCode)
        // The user's choices.
        assertEquals(ThemeId.BRUTAL, reset.appearance.themeId)
        assertEquals("Template", reset.alarmDefaults.label)
        assertEquals(30, reset.reliability.rebootGraceMinutes)
        assertFalse(reset.holidays.builtInThai)
        assertTrue(reset.smartThings.enabled)
        assertEquals("home", reset.smartThings.locationId)
    }

    @Test
    fun theAgentMarksARestoreAndTheNextStartResetsTheSettingsOnce() {
        val agent = Robolectric.setupBackupAgent(RestoreMarkerAgent::class.java)
        agent.onRestoreFinished()
        assertTrue(RestoredData.isMarked(context))

        val settings = FakeSettingsRepository(restored)
        assertTrue(RestoredData.resetIfRestored(context, settings))
        assertEquals(restored.withoutDeviceState(), settings.state.value)
        assertFalse("the mark is gone", RestoredData.isMarked(context))

        // The user sets the phone up again; later starts leave the settings alone.
        val setUp = settings.state.value.copy(onboardingCompleted = true)
        settings.state.value = setUp
        assertFalse(RestoredData.resetIfRestored(context, settings))
        assertEquals(setUp, settings.state.value)
    }

    @Test
    fun withoutARestoreNothingChanges() {
        val settings = FakeSettingsRepository(restored)
        assertFalse(RestoredData.resetIfRestored(context, settings))
        assertEquals(restored, settings.state.value)
    }

    @Test
    fun aFailedResetKeepsTheMarkForTheNextStart() {
        RestoredData.mark(context)
        val broken = object : io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository {
            override val settings = kotlinx.coroutines.flow.flowOf(restored)
            override suspend fun current() = restored
            override suspend fun update(transform: (AppSettings) -> AppSettings) = throw java.io.IOException("disk full")
        }
        assertFalse(RestoredData.resetIfRestored(context, broken))
        assertTrue(RestoredData.isMarked(context))
    }

    @Test
    fun theMarkLivesInDeviceProtectedStorageThatIsNeverBackedUp() {
        val mark = RestoredData.markFile(context)
        assertEquals("no_backup", mark.parentFile?.name)
        assertTrue(mark.path, mark.path.contains(context.createDeviceProtectedStorageContext().dataDir.path))
    }

    @Test
    fun theManifestDeclaresTheAgentAndKeepsAutoBackup() {
        val info = context.applicationInfo
        assertEquals(RestoreMarkerAgent::class.java.name, info.backupAgentName)
        assertTrue("Auto Backup (full backup) stays on", info.flags and ApplicationInfo.FLAG_FULL_BACKUP_ONLY != 0)
        assertTrue(info.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0)
        // The rules that decide what is backed up are unchanged (BackupRulesTest checks them).
        assertTrue(R.xml.data_extraction_rules != 0 && R.xml.backup_rules != 0)
    }
}
