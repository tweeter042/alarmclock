package io.github.tweeter042.alarmclock.feature.settings.backup

import io.github.tweeter042.alarmclock.core.model.service.BackupSummary
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeBackupManager
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeLocalizedError
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleBackup
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupLogicTest {
    private val day = 24 * 3_600_000L
    private val on = BackupSettings(autoBackupEnabled = true, treeUri = "content://tree/backups", intervalDays = 3)

    @Test
    fun exportNamesUseTheLocalDateAndNeverLookLikeAutomaticBackups() {
        val name = BackupLogic.exportFileName(TestTime.NOW_MILLIS, TestTime.ZONE)
        assertEquals("alarm-clock-backup-2026-11-29.json", name)
        // core:data prunes only "alarmclock-backup-YYYYMMDD-HHmm.json" files.
        assertFalse(name.matches(Regex("""^alarmclock-backup-\d{8}-\d{4}.*\.json$""")))
    }

    @Test
    fun countsKeepOnlyWhatTheBackupContains() {
        val summary = BackupSummary(alarms = 6, groups = 0, timers = 3, worldClocks = 0, holidays = 0, other = 2, createdAt = 0, appVersion = "1.0.0")
        assertEquals(
            listOf(BackupCountKind.ALARMS to 6, BackupCountKind.TIMERS to 3, BackupCountKind.OTHER to 2),
            BackupLogic.counts(summary),
        )
        assertTrue(BackupLogic.counts(summary.copy(alarms = 0, timers = 0, other = 0)).isEmpty())
    }

    @Test
    fun scheduleDependsOnSwitchFolderAndInterval() {
        assertEquals(AutoBackupSchedule(enabled = true, intervalDays = 3), AutoBackupSchedule.of(on))
        assertFalse(AutoBackupSchedule.of(on.copy(treeUri = null)).enabled)
        assertFalse(AutoBackupSchedule.of(on.copy(treeUri = " ")).enabled)
        assertFalse(AutoBackupSchedule.of(on.copy(autoBackupEnabled = false)).enabled)
        assertEquals(30, AutoBackupSchedule.of(on.copy(intervalDays = 400)).intervalDays)
        assertEquals(1, AutoBackupSchedule.of(on.copy(intervalDays = 0)).intervalDays)
        // The last backup time does not change the schedule.
        assertEquals(AutoBackupSchedule.of(on), AutoBackupSchedule.of(on.copy(lastBackupAt = 123L)))
    }

    @Test
    fun aBackupIsDueAfterTheIntervalLessAMargin() {
        val now = TestTime.NOW_MILLIS
        assertTrue(BackupLogic.isDue(on, now))
        assertFalse(BackupLogic.isDue(on.copy(lastBackupAt = now - day), now))
        assertFalse(BackupLogic.isDue(on.copy(lastBackupAt = now - 3 * day + 3 * 3_600_000L), now))
        assertTrue(BackupLogic.isDue(on.copy(lastBackupAt = now - 3 * day + 3_600_000L), now))
        assertTrue(BackupLogic.isDue(on.copy(lastBackupAt = now + day), now))
        assertFalse(BackupLogic.isDue(on.copy(autoBackupEnabled = false), now))
    }

    @Test
    fun runnerBacksUpWhenDueAndSkipsOtherwise() = runTest {
        val settings = FakeSettingsRepository(AppSettings(backup = on))
        val backup = FakeBackupManager()
        assertEquals(AutoBackupRunner.Outcome.DONE, AutoBackupRunner.run(settings, backup, unlocked = true, attempt = 0, nowMillis = TestTime.NOW_MILLIS))
        assertEquals(1, backup.autoBackups)

        settings.state.value = AppSettings(backup = on.copy(lastBackupAt = TestTime.NOW_MILLIS - 3_600_000L))
        assertEquals(AutoBackupRunner.Outcome.SKIPPED, AutoBackupRunner.run(settings, backup, unlocked = true, attempt = 0, nowMillis = TestTime.NOW_MILLIS))
        settings.state.value = AppSettings(backup = on.copy(autoBackupEnabled = false))
        assertEquals(AutoBackupRunner.Outcome.SKIPPED, AutoBackupRunner.run(settings, backup, unlocked = true, attempt = 0, nowMillis = TestTime.NOW_MILLIS))
        assertEquals(1, backup.autoBackups)
    }

    @Test
    fun runnerRetriesThenGivesUp() = runTest {
        val settings = FakeSettingsRepository(AppSettings(backup = on))
        val backup = FakeBackupManager(failure = FakeLocalizedError(1))
        assertEquals(AutoBackupRunner.Outcome.RETRY, AutoBackupRunner.run(settings, backup, unlocked = true, attempt = 0, nowMillis = TestTime.NOW_MILLIS))
        assertEquals(AutoBackupRunner.Outcome.RETRY, AutoBackupRunner.run(settings, backup, unlocked = true, attempt = 1, nowMillis = TestTime.NOW_MILLIS))
        assertEquals(AutoBackupRunner.Outcome.GAVE_UP, AutoBackupRunner.run(settings, backup, unlocked = true, attempt = 2, nowMillis = TestTime.NOW_MILLIS))
        // Before the first unlock nothing is attempted.
        assertEquals(AutoBackupRunner.Outcome.RETRY, AutoBackupRunner.run(settings, FakeBackupManager(), unlocked = false, attempt = 5, nowMillis = TestTime.NOW_MILLIS))
    }

    @Test
    fun outcomesMapToWorkResults() {
        assertEquals(androidx.work.ListenableWorker.Result.success(), AutoBackupRunner.Outcome.DONE.toWorkResult())
        assertEquals(androidx.work.ListenableWorker.Result.success(), AutoBackupRunner.Outcome.SKIPPED.toWorkResult())
        assertEquals(androidx.work.ListenableWorker.Result.retry(), AutoBackupRunner.Outcome.RETRY.toWorkResult())
        assertEquals(androidx.work.ListenableWorker.Result.failure(), AutoBackupRunner.Outcome.GAVE_UP.toWorkResult())
        assertEquals(6, SampleBackup.summary.alarms)
    }
}
