package io.github.tweeter042.alarmclock.core.alarm.internal

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import io.github.tweeter042.alarmclock.core.alarm.EngineLog

/**
 * Small engine-private state in DEVICE-PROTECTED storage (readable in Direct Boot).
 * Ring state itself lives in RingStateStore; this only holds bookkeeping that must survive a
 * process death: the alarm-stream volume to restore, pending "snooze after missions" flags, the
 * boot count of the last schedule (force-stop detection), playlist positions, the sunrises the
 * user stopped and the install marker ([installState]).
 *
 * Never part of Android's backup (the app's backup rules exclude this file), unlike the database.
 */
internal class EnginePrefs(context: Context) {

    /** Whose runtime state the database holds, as far as these prefs know ([installState]). */
    enum class InstallState {
        /** This install's engine has run: the ring state, ledger and timers are its own. */
        KNOWN,

        /**
         * No engine ran on this install yet: a fresh install, or Android restored the app's data
         * (the database, without these prefs) on a new phone or after a reinstall.
         */
        NEW,

        /** The prefs cannot be read: nothing is known. */
        UNREADABLE,
    }

    /**
     * [InstallState.KNOWN] once [markInstallKnown] ran — or if anything else is stored here: an
     * engine of an older version (without the marker) ran on this install, e.g. before an update.
     */
    fun installState(): InstallState = read {
        if (getBoolean(KEY_INSTALL_KNOWN, false) || all.isNotEmpty()) InstallState.KNOWN else InstallState.NEW
    } ?: InstallState.UNREADABLE

    /** Remembers that this install's engine has started (synchronously: it decides the next start). */
    fun markInstallKnown() = write(commit = true) { putBoolean(KEY_INSTALL_KNOWN, true) }

    private val prefs: SharedPreferences by lazy {
        val deviceContext = if (context.isDeviceProtectedStorage) context else context.createDeviceProtectedStorageContext()
        deviceContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    /** Alarm-stream volume before the engine overrode it, or null if not overridden. */
    var savedAlarmVolume: Int?
        get() = read { getInt(KEY_SAVED_VOLUME, -1).takeIf { it >= 0 } }
        set(value) = write(commit = true) { if (value == null) remove(KEY_SAVED_VOLUME) else putInt(KEY_SAVED_VOLUME, value) }

    var pendingSnooze: Set<String>
        get() = read { getStringSet(KEY_PENDING_SNOOZE, null)?.toSet() } ?: emptySet()
        set(value) = write { putStringSet(KEY_PENDING_SNOOZE, value.toSet()) }

    /** Settings.Global.BOOT_COUNT when the schedule was last registered. */
    var lastScheduleBootCount: Int?
        get() = read { getInt(KEY_BOOT_COUNT, -1).takeIf { it >= 0 } }
        set(value) = write { if (value == null) remove(KEY_BOOT_COUNT) else putInt(KEY_BOOT_COUNT, value) }

    /** Sunrises the user stopped ("Stop sunrise"), as (alarm id, occurrence) pairs. */
    val stoppedSunrises: Set<Pair<Long, Long>>
        get() = read { getStringSet(KEY_STOPPED_SUNRISES, null) }.orEmpty().mapNotNullTo(HashSet(), ::parseOccurrence)

    /** Remembers a stopped sunrise; entries of occurrences older than [keepAfter] are dropped. */
    fun addStoppedSunrise(alarmId: Long, occurrenceAt: Long, keepAfter: Long) {
        val kept = stoppedSunrises.filterTo(HashSet()) { (_, occurrence) -> occurrence >= keepAfter } + (alarmId to occurrenceAt)
        write(commit = true) { putStringSet(KEY_STOPPED_SUNRISES, kept.mapTo(HashSet()) { (id, at) -> "$id:$at" }) }
    }

    fun playlistPosition(alarmId: Long): Int = read { getInt(KEY_PLAYLIST + alarmId, 0) } ?: 0

    fun setPlaylistPosition(alarmId: Long, position: Int) = write { putInt(KEY_PLAYLIST + alarmId, position) }

    private inline fun <T> read(block: SharedPreferences.() -> T): T? =
        try {
            prefs.block()
        } catch (t: Throwable) {
            EngineLog.engine.w("Engine state unreadable", t)
            null
        }

    /** [commit] = write synchronously: the saved alarm volume must survive a process death right after. */
    @SuppressLint("ApplySharedPref")
    private inline fun write(commit: Boolean = false, block: SharedPreferences.Editor.() -> Unit) {
        try {
            val editor = prefs.edit().apply(block)
            if (commit) editor.commit() else editor.apply()
        } catch (t: Throwable) {
            EngineLog.engine.w("Engine state not saved", t)
        }
    }

    private companion object {
        const val FILE = "alarmclock_engine_state"
        const val KEY_SAVED_VOLUME = "saved_alarm_volume"
        const val KEY_PENDING_SNOOZE = "pending_snooze"
        const val KEY_BOOT_COUNT = "schedule_boot_count"
        const val KEY_PLAYLIST = "playlist_position_"
        const val KEY_STOPPED_SUNRISES = "stopped_sunrises"
        const val KEY_INSTALL_KNOWN = "install_known"

        fun parseOccurrence(entry: String): Pair<Long, Long>? {
            val id = entry.substringBefore(':', "").toLongOrNull() ?: return null
            val at = entry.substringAfter(':', "").toLongOrNull() ?: return null
            return id to at
        }
    }
}

/** The device boot counter (Settings.Global.BOOT_COUNT), or null if unavailable. */
internal object BootCount {
    fun current(context: Context): Int? =
        try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
        } catch (t: Throwable) {
            null
        }
}
