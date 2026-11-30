package io.github.tweeter042.alarmclock.backup

import android.content.Context
import android.util.Log
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BackupSettings
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

/**
 * Data that Android's backup restored (a new phone, or this one after a reinstall) carries the
 * other install's device state in the settings: Samsung settings the user confirmed there, its
 * last test alarm, its backup folder (whose permission belongs to that install), its SmartThings
 * token expiry (tokens are never backed up), its holiday calendars (calendar ids are numbered by
 * each phone) and onboarding done. Left alone, onboarding and the Samsung protection steps never
 * run here, the health check calls unconfirmed Samsung settings confirmed, and automatic backups
 * fail every run for want of a folder permission.
 *
 * [RestoreMarkerAgent] marks a restore in device-protected `no_backup/` (never backed up, readable
 * before the first unlock); the next start, before the engine runs, resets that state
 * ([withoutDeviceState]) and removes the mark. A JSON restore keeps the device's state the same way
 * (core:data `keepingDeviceStateOf`). The engine forgets the restored ring state, schedule ledger
 * and running timers by itself (core:alarm install marker).
 */
object RestoredData {

    private const val TAG = "AlarmClock/Restore"
    private const val MARK = "restored_by_android_backup"
    private const val TIMEOUT_MILLIS = 5_000L

    /** The mark file (device-protected storage, no_backup/). */
    internal fun markFile(context: Context): File {
        val device = if (context.isDeviceProtectedStorage) context else context.createDeviceProtectedStorageContext()
        return File(device.noBackupFilesDir, MARK)
    }

    /** Called when Android has finished restoring the app's data. */
    fun mark(context: Context) {
        try {
            markFile(context).apply { parentFile?.mkdirs() }.writeText("1")
            Log.i(TAG, "Android restored the app's data: its device state is reset at the next start")
        } catch (e: IOException) {
            Log.w(TAG, "Could not mark the restore (${e.javaClass.simpleName})")
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not mark the restore (${e.javaClass.simpleName})")
        }
    }

    /** True while a restore waits to be handled. */
    fun isMarked(context: Context): Boolean = markFile(context).exists()

    /**
     * If Android restored the app's data since the last start, resets the device state in
     * [settings] and removes the mark; returns true then. Blocks for the settings write (a few
     * milliseconds, once after a restore) so that nothing that starts afterwards — the engine, the
     * automatic backups, the first screen — sees another install's state. A failed write keeps the
     * mark, so the next start tries again.
     */
    fun resetIfRestored(context: Context, settings: SettingsRepository): Boolean {
        val mark = markFile(context)
        if (!mark.exists()) return false
        val done = runBlocking {
            withTimeoutOrNull(TIMEOUT_MILLIS) {
                runCatching { settings.update { it.withoutDeviceState() } }
                    .onFailure { Log.w(TAG, "Could not reset the restored device state (${it.javaClass.simpleName})") }
                    .isSuccess
            } == true
        }
        if (!done) return false
        if (!mark.delete()) Log.w(TAG, "Could not remove the restore mark")
        Log.i(TAG, "Restored data: the other install's device state was reset")
        return true
    }
}

/**
 * These settings without the state of the device or install they were used on (see
 * [RestoredData]); everything the user chose stays. Onboarding runs again (permissions and the
 * Samsung protection have to be granted on this phone), the "What's new" record starts over like a
 * fresh install. The counterpart of core:data's `keepingDeviceStateOf` for JSON restores.
 */
internal fun AppSettings.withoutDeviceState(): AppSettings = copy(
    reliability = reliability.copy(manualChecks = emptyMap(), lastTestAt = null, lastTestOk = null),
    holidays = holidays.copy(calendarIds = emptyList(), lastCalendarImportAt = null),
    smartThings = smartThings.copy(accessTokenExpiresAt = null),
    backup = BackupSettings(intervalDays = backup.intervalDays),
    onboardingCompleted = false,
    lastSeenVersionCode = 0,
)
