package io.github.tweeter042.alarmclock.feature.settings.backup

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import io.github.tweeter042.alarmclock.feature.settings.testing.FakeSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AutoBackupSchedulerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val on = BackupSettings(autoBackupEnabled = true, treeUri = "content://tree/backups", intervalDays = 3)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setMinimumLoggingLevel(Log.DEBUG).setExecutor(SynchronousExecutor()).build(),
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun work(): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(AutoBackupScheduler.WORK_NAME).get()

    @Test
    fun enqueuesAPeriodicJobWhenOnAndCancelsItWhenOff() {
        AutoBackupScheduler.sync(context, on)
        val enqueued = work().single()
        assertEquals(WorkInfo.State.ENQUEUED, enqueued.state)
        assertEquals(TimeUnit.DAYS.toMillis(3), enqueued.periodicityInfo?.repeatIntervalMillis)
        assertTrue(enqueued.constraints.requiresBatteryNotLow())

        AutoBackupScheduler.sync(context, on.copy(intervalDays = 7))
        assertEquals(TimeUnit.DAYS.toMillis(7), work().single().periodicityInfo?.repeatIntervalMillis)

        AutoBackupScheduler.sync(context, on.copy(autoBackupEnabled = false))
        assertEquals(WorkInfo.State.CANCELLED, work().single().state)
    }

    @Test
    fun aMissingFolderMeansNoJob() {
        AutoBackupScheduler.sync(context, on.copy(treeUri = null))
        assertTrue(work().all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun theStartHelperFollowsTheSettings() {
        val settings = FakeSettingsRepository(AppSettings())
        AutoBackupScheduler.start(context, settings, scope)
        assertTrue(work().isEmpty() || work().all { it.state == WorkInfo.State.CANCELLED })
        settings.state.value = AppSettings(backup = on)
        assertEquals(WorkInfo.State.ENQUEUED, work().single().state)
        // The time of the last backup does not reschedule.
        val id = work().single().id
        settings.state.value = AppSettings(backup = on.copy(lastBackupAt = 1L))
        assertEquals(id, work().single().id)
        settings.state.value = AppSettings(backup = on.copy(autoBackupEnabled = false))
        assertEquals(WorkInfo.State.CANCELLED, work().single().state)
    }
}
