package io.github.tweeter042.alarmclock.feature.settings.backup

import android.content.Context
import android.os.UserManager
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.tweeter042.alarmclock.core.model.AppGraphProvider
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.BackupManager
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private const val TAG = "AlarmClock/Backup"

/**
 * The automatic backup: a periodic WorkManager job that writes a dated backup into the folder
 * chosen in Settings › Backup & restore (`BackupManager.autoBackupNow`).
 *
 * WorkManager keeps its database in credential-encrypted storage, so the job is only enqueued
 * after the first unlock ([AutoBackupScheduler]); backups are never needed for ringing.
 */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as? AppGraphProvider)?.appGraph ?: return Result.failure()
        val result = AutoBackupRunner.run(
            settings = graph.settings,
            backup = graph.backup,
            unlocked = isUserUnlocked(applicationContext),
            attempt = runAttemptCount,
            nowMillis = System.currentTimeMillis(),
        )
        if (result == AutoBackupRunner.Outcome.GAVE_UP) BackupNotifier.showFailed(applicationContext)
        return result.toWorkResult()
    }
}

/** The worker's decisions, without WorkManager (unit tested). */
object AutoBackupRunner {
    /** Attempts of one scheduled run before it gives up until the next period. */
    const val MAX_ATTEMPTS = 3

    enum class Outcome {
        /** A backup was written. */
        DONE,

        /** Nothing to do (turned off, no folder, or a recent backup exists). */
        SKIPPED,

        /** Failed; try again with backoff. */
        RETRY,

        /** Failed [MAX_ATTEMPTS] times; the next period tries again. */
        GAVE_UP,
        ;

        fun toWorkResult(): ListenableWorker.Result = when (this) {
            DONE, SKIPPED -> ListenableWorker.Result.success()
            RETRY -> ListenableWorker.Result.retry()
            GAVE_UP -> ListenableWorker.Result.failure()
        }
    }

    suspend fun run(
        settings: SettingsRepository,
        backup: BackupManager,
        unlocked: Boolean,
        attempt: Int,
        nowMillis: Long,
    ): Outcome {
        if (!unlocked) return Outcome.RETRY
        val current = try {
            settings.current().backup
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Settings unreadable (${e.javaClass.simpleName})")
            return failed(attempt)
        }
        if (!BackupLogic.isDue(current, nowMillis)) return Outcome.SKIPPED
        return backup.autoBackupNow().fold(
            onSuccess = { Outcome.DONE },
            onFailure = { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Automatic backup failed (${error.javaClass.simpleName})")
                failed(attempt)
            },
        )
    }

    private fun failed(attempt: Int): Outcome = if (attempt + 1 >= MAX_ATTEMPTS) Outcome.GAVE_UP else Outcome.RETRY
}

/** Keeps the periodic automatic-backup job in line with the settings. */
object AutoBackupScheduler {
    const val WORK_NAME = "settings_auto_backup"

    /**
     * Enqueues (or updates) the periodic job when automatic backup is on and a folder is chosen,
     * cancels it otherwise. Does nothing before the first unlock (WorkManager is unavailable).
     */
    fun sync(context: Context, backup: BackupSettings) {
        val app = context.applicationContext ?: context
        if (!isUserUnlocked(app)) return
        try {
            val workManager = WorkManager.getInstance(app)
            val schedule = AutoBackupSchedule.of(backup)
            if (schedule.enabled) {
                val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(schedule.intervalDays.toLong(), TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_MINUTES, TimeUnit.MINUTES)
                    .addTag(WORK_NAME)
                    .build()
                workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
            } else {
                workManager.cancelUniqueWork(WORK_NAME)
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "WorkManager unavailable; automatic backup not scheduled (${e.javaClass.simpleName})")
        }
    }

    /**
     * Start helper for the app: keeps the job in sync with the settings for the life of [scope]
     * (also after a restore or reinstall). Call once from `Application.onCreate` when the user is
     * unlocked, e.g. `AutoBackupScheduler.start(this, appGraph.settings, appGraph.appScope)`.
     */
    fun start(context: Context, settings: SettingsRepository, scope: CoroutineScope): Job {
        val app = context.applicationContext ?: context
        return scope.launch {
            settings.settings
                .map { it.backup }
                .distinctUntilChanged { old, new -> AutoBackupSchedule.of(old) == AutoBackupSchedule.of(new) }
                .catch { e -> Log.w(TAG, "Backup settings unreadable (${e.javaClass.simpleName})") }
                .collect { sync(app, it) }
        }
    }

    private const val BACKOFF_MINUTES = 15L
}

internal fun isUserUnlocked(context: Context): Boolean =
    context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true
