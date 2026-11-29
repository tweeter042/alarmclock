package io.github.tweeter042.alarmclock.feature.sleep.calculator

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import io.github.tweeter042.alarmclock.feature.sleep.internal.isUserUnlockedSafe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where the wake-up calculator kept the time to fall asleep before it became part of the
 * settings: a SharedPreferences file of this module, in credential-encrypted storage.
 */
internal interface LegacyFallAsleepStore {
    /** False while the old file cannot be read (credential-encrypted storage, before the first unlock). */
    val isAvailable: Boolean

    /** True while anything of the old file is left. */
    fun exists(): Boolean

    /** The old value in minutes; null if there is none or it is not a number. */
    fun read(): Int?

    /** Removes the old value and deletes its file. */
    fun delete()
}

/** The calculator's preferences file as builds before the move wrote it. */
internal class PrefsLegacyFallAsleepStore(context: Context) : LegacyFallAsleepStore {
    private val app: Context = context.applicationContext ?: context
    private val prefs: SharedPreferences by lazy { app.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    override val isAvailable: Boolean get() = app.isUserUnlockedSafe()

    override fun exists(): Boolean = prefs.all.isNotEmpty()

    override fun read(): Int? = if (prefs.contains(KEY)) runCatching { prefs.getInt(KEY, 0) }.getOrNull() else null

    // The KTX edit { } returns nothing; this needs commit()'s result.
    @SuppressLint("UseKtx")
    override fun delete() {
        // The value first, committed, so it can never be moved twice; then the file itself.
        val cleared = runCatching { prefs.edit().clear().commit() }.getOrDefault(false)
        val deleted = runCatching { app.deleteSharedPreferences(FILE) }.getOrDefault(false)
        if (!cleared && !deleted) SleepTrace.w("The old fall-asleep preference could not be removed")
    }

    companion object {
        const val FILE = "sleep_calculator"
        const val KEY = "fall_asleep_minutes"
    }
}

/**
 * Moves the time to fall asleep from the wake-up calculator's old preference
 * ([PrefsLegacyFallAsleepStore]) into `AppSettings.bedtime.fallAsleepMinutes`, where it is backed
 * up with the rest of the settings. A one-time move: once the value is in the settings, the old
 * key and its file are deleted, so later runs find nothing (and cost next to nothing).
 *
 * - The old value is clamped to [BedtimeSettings.FALL_ASLEEP_MINUTES_RANGE].
 * - Settings that already hold a time of their own (anything but the default) win: only this
 *   build writes one, so it is newer than the old preference. The check and the write are one
 *   settings update, so a run can never overwrite a choice made in the meantime.
 * - Before the first unlock the old file cannot be read: nothing happens and a later run moves it.
 * - The settings are written before the old value is deleted: a run that is cut off (or fails to
 *   write) leaves the old value for the next run, so it is never lost.
 *
 * It runs at app start ([io.github.tweeter042.alarmclock.feature.sleep.SleepServices.start]),
 * after the first unlock (`SleepBootReceiver`, BOOT_COMPLETED) and before the calculator shows
 * or changes the value ([WakeCalculatorViewModel]).
 */
internal class FallAsleepMigration(
    private val settings: SettingsRepository,
    private val legacy: LegacyFallAsleepStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    enum class Outcome {
        /** Nothing to move: never stored, or moved before. */
        NOTHING,

        /** Credential-encrypted storage is still locked: a later run moves it. */
        NOT_YET,

        /** The old value is now in the settings. */
        MOVED,

        /** The settings already had their own value, which wins; the old value is gone. */
        SETTINGS_KEPT,

        /** The old value was not a number; it is gone. */
        DISCARDED,
    }

    /** Moves the old value if there is one; throws if the settings cannot be written (nothing is deleted then). */
    suspend fun run(): Outcome = withContext(io) {
        if (!legacy.isAvailable) return@withContext Outcome.NOT_YET
        if (!legacy.exists()) return@withContext Outcome.NOTHING
        val old = legacy.read()
        val outcome = if (old == null) Outcome.DISCARDED else moveIntoSettings(old.coerceIn(BedtimeSettings.FALL_ASLEEP_MINUTES_RANGE))
        legacy.delete()
        SleepTrace.i("Time to fall asleep moved to the settings: $outcome")
        outcome
    }

    /** [run] that never throws (failures are logged and retried by a later run); null if it failed. */
    suspend fun runSafely(): Outcome? = try {
        run()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SleepTrace.e("Time to fall asleep not moved to the settings", e)
        null
    }

    private suspend fun moveIntoSettings(minutes: Int): Outcome {
        var moved = false
        settings.update { s ->
            moved = s.bedtime.fallAsleepMinutes == BedtimeSettings.DEFAULT_FALL_ASLEEP_MINUTES
            if (moved) s.copy(bedtime = s.bedtime.copy(fallAsleepMinutes = minutes)) else s
        }
        return if (moved) Outcome.MOVED else Outcome.SETTINGS_KEPT
    }

    companion object {
        /** The migration of the app (its settings, the old preferences file of [context]). */
        fun create(context: Context, settings: SettingsRepository = context.appGraph().settings): FallAsleepMigration =
            FallAsleepMigration(settings, PrefsLegacyFallAsleepStore(context))
    }
}
