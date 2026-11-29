package io.github.tweeter042.alarmclock.feature.settings.backup

import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeBackupManager
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeBackupStorage
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeLocalizedError
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import io.github.tweeter042.alarmclock.feature.settings.testing.MainDispatcherRule
import io.github.tweeter042.alarmclock.feature.settings.testing.SampleBackup
import io.github.tweeter042.alarmclock.feature.settings.testing.TestTime
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Backup flows with a fake BackupManager: export, import (merge / replace), automatic backups. */
class BackupViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val folder = "content://tree/primary%3ABackups"
    private val settings = FakeSettingsRepository()
    private val manager = FakeBackupManager()
    private val storage = FakeBackupStorage()

    private fun vm() = BackupViewModel(settings, manager, storage, io = Dispatchers.Unconfined, clock = { TestTime.NOW_MILLIS })

    @Test
    fun exportWritesTheBackupIntoTheChosenDocument() {
        val vm = vm()
        vm.export("content://doc/1")
        assertEquals(FakeBackupManager.MARKER, storage.documents.getValue("content://doc/1").toString())
        assertEquals(BackupResult.Exported(SampleBackup.summary), vm.state.value.result)
        assertNull(vm.state.value.running)
        vm.consumeResult()
        assertNull(vm.state.value.result)
    }

    @Test
    fun aFailedExportShowsTheErrorsOwnMessage() {
        manager.failure = FakeLocalizedError(messageRes = 4242)
        val vm = vm()
        vm.export("content://doc/1")
        assertEquals(BackupResult.Failed(BackupOperation.EXPORT, 4242), vm.state.value.result)
    }

    @Test
    fun anUnexpectedFailureFallsBackToTheGenericMessage() {
        manager.failure = IllegalStateException("boom")
        val vm = vm()
        vm.export("content://doc/1")
        assertEquals(BackupResult.Failed(BackupOperation.EXPORT, null), vm.state.value.result)
    }

    @Test
    fun importMergesOrReplaces() {
        storage.inputs["content://doc/in"] = "{backup}"
        val vm = vm()
        vm.import("content://doc/in", replace = false)
        assertEquals(listOf("{backup}" to false), manager.imported)
        assertEquals(BackupResult.Imported(SampleBackup.summary, replaced = false), vm.state.value.result)

        vm.import("content://doc/in", replace = true)
        assertEquals("{backup}" to true, manager.imported.last())
        assertEquals(BackupResult.Imported(SampleBackup.summary, replaced = true), vm.state.value.result)
        // A restore may bring other backup settings: the schedule is synced again.
        assertTrue(storage.schedules.isNotEmpty())
    }

    @Test
    fun importOfAMissingFileFails() {
        val vm = vm()
        vm.import("content://doc/gone", replace = false)
        assertEquals(BackupResult.Failed(BackupOperation.IMPORT, null), vm.state.value.result)
        assertTrue(manager.imported.isEmpty())
    }

    @Test
    fun importFailureCarriesTheLocalizedMessage() {
        storage.inputs["content://doc/in"] = "not json"
        manager.failure = FakeLocalizedError(messageRes = 7)
        val vm = vm()
        vm.import("content://doc/in", replace = true)
        assertEquals(BackupResult.Failed(BackupOperation.IMPORT, 7), vm.state.value.result)
    }

    @Test
    fun automaticBackupNeedsAFolder() {
        val vm = vm()
        vm.setAutoBackup(true)
        assertFalse(settings.state.value.backup.autoBackupEnabled)

        vm.chooseFolder(folder, enable = true)
        assertEquals(listOf(folder), storage.takenFolders)
        val backup = settings.state.value.backup
        assertEquals(folder, backup.treeUri)
        assertTrue(backup.autoBackupEnabled)
        assertEquals(AutoBackupSchedule(enabled = true, intervalDays = 1), AutoBackupSchedule.of(storage.schedules.last()))

        vm.setAutoBackup(false)
        assertFalse(settings.state.value.backup.autoBackupEnabled)
        assertFalse(AutoBackupSchedule.of(storage.schedules.last()).enabled)
    }

    @Test
    fun changingTheFolderAloneDoesNotTurnAutomaticBackupOn() {
        val vm = vm()
        vm.chooseFolder(folder)
        assertEquals(folder, settings.state.value.backup.treeUri)
        assertFalse(settings.state.value.backup.autoBackupEnabled)
        assertFalse(AutoBackupSchedule.of(storage.schedules.last()).enabled)
    }

    @Test
    fun choosingAnotherFolderReleasesTheOldOne() {
        settings.state.value = AppSettings(backup = BackupSettings(autoBackupEnabled = true, treeUri = "content://tree/old"))
        val vm = vm()
        vm.chooseFolder(folder)
        assertEquals(listOf("content://tree/old"), storage.releasedFolders)
        assertEquals(folder, settings.state.value.backup.treeUri)
    }

    @Test
    fun aFolderWhoseAccessCannotBeKeptIsRejected() {
        storage.canKeepFolders = false
        val vm = vm()
        vm.chooseFolder(folder)
        assertNull(settings.state.value.backup.treeUri)
        assertEquals(BackupResult.Failed(BackupOperation.CHOOSE_FOLDER, null), vm.state.value.result)
    }

    @Test
    fun folderNameAndLostAccessAreShown() {
        storage.names[folder] = "Backups"
        settings.state.value = AppSettings(backup = BackupSettings(autoBackupEnabled = true, treeUri = folder))
        val vm = vm()
        assertEquals("Backups", vm.state.value.folderName)
        assertTrue(vm.state.value.folderWritable)
        storage.writable = false
        vm.refreshFolder()
        assertFalse(vm.state.value.folderWritable)
    }

    @Test
    fun intervalIsKeptInRange() {
        val vm = vm()
        vm.setInterval(7)
        assertEquals(7, settings.state.value.backup.intervalDays)
        vm.setInterval(99)
        assertEquals(30, settings.state.value.backup.intervalDays)
    }

    @Test
    fun backUpNowReportsTheTime() {
        settings.state.value = AppSettings(backup = BackupSettings(autoBackupEnabled = true, treeUri = folder))
        val vm = vm()
        vm.backUpNow()
        assertEquals(1, manager.autoBackups)
        assertEquals(BackupResult.BackedUp(TestTime.NOW_MILLIS), vm.state.value.result)

        manager.failure = FakeLocalizedError(messageRes = 9)
        vm.backUpNow()
        assertEquals(BackupResult.Failed(BackupOperation.BACK_UP_NOW, 9), vm.state.value.result)
    }
}
