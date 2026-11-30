package io.github.tweeter042.alarmclock.backup

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.FakeSettingsRepository
import io.github.tweeter042.alarmclock.R
import io.github.tweeter042.alarmclock.TestApplication
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.entity.CalendarAlarmRule
import io.github.tweeter042.alarmclock.core.model.entity.CalendarChoiceState
import io.github.tweeter042.alarmclock.core.model.entity.CalendarIdentity
import io.github.tweeter042.alarmclock.core.model.repository.CalendarRuleRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import io.github.tweeter042.alarmclock.core.model.settings.HolidaySettings
import io.github.tweeter042.alarmclock.core.model.settings.ReliabilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** Calendar alarm rules in memory; writes fail while [failWrites]. */
private class MemoryCalendarRules(initial: List<CalendarAlarmRule>) : CalendarRuleRepository {
    var rows: List<CalendarAlarmRule> = initial
    var failWrites = false
    override fun observe(): Flow<List<CalendarAlarmRule>> = flowOf(rows)
    override suspend fun getAll(): List<CalendarAlarmRule> = rows
    override suspend fun get(id: Long): CalendarAlarmRule? = rows.firstOrNull { it.id == id }
    override suspend fun upsert(rule: CalendarAlarmRule): Long {
        if (failWrites) throw java.io.IOException("disk full")
        rows = rows.map { if (it.id == rule.id) rule else it }
        return rule.id
    }
    override suspend fun delete(id: Long) {
        rows = rows.filterNot { it.id == id }
    }
}

/**
 * Android's backup (cloud backup, device transfer) brings back another install's device state
 * with the settings, and calendar ids numbered by another phone: the restore is marked by the
 * backup agent and the next start resets it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestApplication::class)
class RestoredDataTest {

    private companion object {
        const val THIS_PHONE = "new-phone-hash"
        const val OLD_PHONE = "old-phone-hash"
    }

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

    /** Calendar alarm rules as they come back from the old phone (its calendar ids). */
    private val workIdentity = CalendarIdentity(7, "com.google", "me@gmail.com", "team@group.calendar.google.com", "Work")
    private val workRule = CalendarAlarmRule(id = 1, name = "Work meetings", calendarIds = listOf(7), calendars = listOf(workIdentity))
    private val olderRule = CalendarAlarmRule(id = 2, name = "Saved by 1.1.0", calendarIds = listOf(3))
    private val everyCalendarRule = CalendarAlarmRule(id = 3, name = "Any event")

    private fun rules() = MemoryCalendarRules(listOf(workRule, olderRule, everyCalendarRule))

    @Test
    fun theOtherInstallsDeviceStateIsResetAndTheUsersChoicesStay() {
        val reset = restored.withoutDeviceState()
        // This phone's own: nothing confirmed, no test, no folder permission, no token, no calendars.
        assertEquals(emptyMap<String, Boolean>(), reset.reliability.manualChecks)
        assertNull(reset.reliability.lastTestAt)
        assertNull(reset.reliability.lastTestOk)
        assertEquals(emptyList<Long>(), reset.holidays.calendarIds)
        assertEquals("saved without identities: chosen again", CalendarChoiceState.CHOOSE_AGAIN, reset.holidays.calendarState)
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
        assertTrue(RestoredData.resetIfRestored(context, settings, rules()) { THIS_PHONE })
        assertEquals(restored.withoutDeviceState(), settings.state.value)
        assertFalse("the mark is gone", RestoredData.isMarked(context))

        // The user sets the phone up again; later starts leave the settings alone.
        val setUp = settings.state.value.copy(onboardingCompleted = true)
        settings.state.value = setUp
        assertFalse(RestoredData.resetIfRestored(context, settings, rules()) { THIS_PHONE })
        assertEquals(setUp, settings.state.value)
    }

    @Test
    fun withoutARestoreNothingChanges() {
        val settings = FakeSettingsRepository(restored)
        val rules = rules()
        var asked = false
        assertFalse(RestoredData.resetIfRestored(context, settings, rules) { asked = true; THIS_PHONE })
        assertEquals(restored, settings.state.value)
        assertEquals(listOf(workRule, olderRule, everyCalendarRule), rules.rows)
        assertFalse("this phone is not even looked up", asked)
    }

    @Test
    fun calendarRulesFromAnotherPhoneMatchEveryCalendarUntilTheirCalendarsAreFoundAgain() {
        // Made on the old phone, whose calendar 7 is "Work"; here 7 may be "Birthdays", or nothing.
        RestoredData.mark(context)
        val settings = FakeSettingsRepository(restored.copy(deviceId = OLD_PHONE))
        val rules = rules()
        assertTrue(RestoredData.resetIfRestored(context, settings, rules) { THIS_PHONE })
        val (work, older, any) = rules.rows
        assertEquals("no other calendar of that number", emptyList<Long>(), work.calendarIds)
        assertEquals(listOf(workIdentity), work.calendars)
        assertEquals("found again by its identity (feature:integrations)", CalendarChoiceState.RESTORED, work.calendarState)
        assertEquals(emptyList<Long>(), older.calendarIds)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, older.calendarState)
        assertEquals(everyCalendarRule, any)
        assertTrue(work.enabled && older.enabled)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, settings.state.value.holidays.calendarState)
        assertEquals(emptyList<Long>(), settings.state.value.holidays.calendarIds)
    }

    @Test
    fun dataThatDoesNotSayWhichPhoneMadeItCountsAsAnotherPhones() {
        RestoredData.mark(context)
        val rules = rules()
        assertTrue(RestoredData.resetIfRestored(context, FakeSettingsRepository(restored), rules) { THIS_PHONE })
        assertEquals(emptyList<Long>(), rules.rows[0].calendarIds)
        assertEquals(emptyList<Long>(), rules.rows[1].calendarIds)

        // Nor does a phone whose own id cannot be read.
        RestoredData.mark(context)
        val again = rules()
        assertTrue(RestoredData.resetIfRestored(context, FakeSettingsRepository(restored.copy(deviceId = "")), again) { "" })
        assertEquals(emptyList<Long>(), again.rows[1].calendarIds)
    }

    @Test
    fun onTheSamePhoneTheRulesKeepTheirCalendars() {
        // A reinstall on this phone: its calendar provider still numbers the calendars the same way.
        RestoredData.mark(context)
        val settings = FakeSettingsRepository(restored.copy(deviceId = THIS_PHONE))
        val rules = rules()
        assertTrue(RestoredData.resetIfRestored(context, settings, rules) { THIS_PHONE })
        assertEquals(listOf(7L), rules.rows[0].calendarIds)
        assertEquals("checked against its identity", CalendarChoiceState.RESTORED, rules.rows[0].calendarState)
        assertEquals(olderRule, rules.rows[1])
        assertEquals(listOf(7L, 9L), settings.state.value.holidays.calendarIds)
        assertEquals(CalendarChoiceState.OK, settings.state.value.holidays.calendarState)
        // The settings still name this phone.
        assertEquals(THIS_PHONE, settings.state.value.deviceId)
    }

    @Test
    fun aFailedResetKeepsTheMarkForTheNextStart() {
        RestoredData.mark(context)
        val broken = object : io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository {
            override val settings = kotlinx.coroutines.flow.flowOf(restored)
            override suspend fun current() = restored
            override suspend fun update(transform: (AppSettings) -> AppSettings) = throw java.io.IOException("disk full")
        }
        assertFalse(RestoredData.resetIfRestored(context, broken, rules()) { THIS_PHONE })
        assertTrue(RestoredData.isMarked(context))
    }

    @Test
    fun aFailedRuleWriteKeepsTheMarkAndTheNextStartFinishesTheJob() {
        RestoredData.mark(context)
        val settings = FakeSettingsRepository(restored.copy(deviceId = OLD_PHONE))
        val rules = rules()
        rules.failWrites = true
        assertFalse(RestoredData.resetIfRestored(context, settings, rules) { THIS_PHONE })
        assertTrue(RestoredData.isMarked(context))
        // This phone is not recorded while the restore waits: the next start still compares with the old phone.
        runBlocking { RestoredData.rememberThisPhone(context, settings, THIS_PHONE) }
        assertEquals(OLD_PHONE, settings.state.value.deviceId)

        rules.failWrites = false
        assertTrue(RestoredData.resetIfRestored(context, settings, rules) { THIS_PHONE })
        assertEquals(emptyList<Long>(), rules.rows[0].calendarIds)
        assertEquals(CalendarChoiceState.RESTORED, rules.rows[0].calendarState)
        assertEquals(CalendarChoiceState.CHOOSE_AGAIN, rules.rows[1].calendarState)
        assertEquals("the settings reset twice are reset once", restored.copy(deviceId = OLD_PHONE).withoutDeviceState(), settings.state.value)
        assertFalse(RestoredData.isMarked(context))
    }

    @Test
    fun thisPhoneIsRecordedSoThatLaterBackupsSayWhereTheyWereMade() = runBlocking {
        val settings = FakeSettingsRepository(AppSettings())
        RestoredData.rememberThisPhone(context, settings, THIS_PHONE)
        assertEquals(THIS_PHONE, settings.state.value.deviceId)
        // Unreadable: nothing written.
        RestoredData.rememberThisPhone(context, settings, "")
        assertEquals(THIS_PHONE, settings.state.value.deviceId)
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
