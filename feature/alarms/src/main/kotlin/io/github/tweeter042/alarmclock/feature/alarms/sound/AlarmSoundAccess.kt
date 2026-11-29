package io.github.tweeter042.alarmclock.feature.alarms.sound

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.alarm.PlaylistItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What [AlarmSoundAccess.maintain] did. */
internal data class GrantMaintenance(val released: Int, val refreshed: Int)

/** Files the sound picker added ([items]) and why others were left out (see [Admission]). */
internal data class AddedSounds(
    val items: List<PlaylistItem>,
    val overPlaylist: Int = 0,
    val overLimit: Int = 0,
    /** Admitted, but no lasting access could be taken (the provider does not allow it). */
    val failed: Int = 0,
)

/**
 * Persisted read access to the audio documents alarms play (the rules are [SoundGrants]).
 *
 * Every grant the sound picker takes is recorded as an alarm sound (the module's
 * `alarms_sound_grants` preferences); only those are ever given back. [maintain] runs after app
 * start (from :app, once unlocked and the engine has restored its rings) and before the picker
 * takes new grants; [forget] when the editor saved an alarm that no longer plays some files.
 * Whatever cannot be read for sure (the alarms, rules, settings or the engine's rings) means
 * nothing is given back.
 */
class AlarmSoundAccess(
    context: Context,
    private val graph: AppGraph,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val app: Context = context.applicationContext ?: context

    /** Gives back the stale sound grants and takes those in use again (see [SoundGrants.plan]). Never throws. */
    suspend fun maintain() {
        runMaintenance()
    }

    /** [maintain], with what it did; null when it could not tell which files are in use (then nothing changed). */
    internal suspend fun runMaintenance(): GrantMaintenance? = withContext(Dispatchers.IO) {
        lock.withLock { maintainLocked() }
    }

    /**
     * Takes lasting read access to [picked] documents for a playlist that has [current] songs
     * ([max] at most; 1 for a single file), after [maintain]: within the playlist's room and the
     * app's limit ([SoundGrants.admit]). Blocking work runs on the IO dispatcher.
     */
    internal suspend fun add(picked: List<Uri>, current: List<String>, max: Int): AddedSounds = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                maintainLocked()
                val held = heldGrants().mapTo(HashSet()) { it.uri }
                val owned = owned()
                val admission = SoundGrants.admit(picked.map { it.toString() }.distinct(), current, held, max)
                val items = admission.admitted.mapNotNull { value ->
                    val uri = value.toUri()
                    if (!take(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)) return@mapNotNull null
                    // A grant another part of the app held already stays theirs.
                    if (value !in held) owned += value
                    PlaylistItem(value, SoundDocuments.displayName(app, uri))
                }
                saveOwned(owned)
                AddedSounds(items, admission.overPlaylist, admission.overLimit, failed = admission.admitted.size - items.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Sound files not added (${e.javaClass.simpleName})")
                AddedSounds(emptyList(), failed = picked.size)
            }
        }
    }

    /**
     * The editor saved an alarm that no longer plays [dropped]: gives their access back at once
     * unless something else uses them (in the app's scope, which outlives the editor; the job is
     * returned for tests). No draft can hold them: the only editor just saved. Never throws.
     */
    fun forget(dropped: Set<String>): Job? {
        if (dropped.isEmpty()) return null
        return graph.appScope.launch {
            withContext(Dispatchers.IO) {
                lock.withLock {
                    try {
                        val inUse = inUse() ?: return@withLock
                        val owned = owned()
                        heldGrants()
                            .filter { it.uri in dropped && it.uri in owned && it.uri !in inUse }
                            .forEach { if (release(it)) owned -= it.uri }
                        saveOwned(owned)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Sound access not given back (${e.javaClass.simpleName})")
                    }
                }
            }
        }
    }

    private suspend fun maintainLocked(): GrantMaintenance? = try {
        val held = heldGrants()
        val owned = owned()
        // Forget what Android no longer holds (released elsewhere, or the file's provider revoked it).
        owned.retainAll(held.mapTo(HashSet()) { it.uri })
        val inUse = inUse()
        val result = if (inUse == null) {
            null
        } else {
            val plan = SoundGrants.plan(held, owned, inUse, clock())
            val released = plan.release.count { grant -> release(grant).also { if (it) owned -= grant.uri } }
            val refreshed = plan.refresh.count { take(it.uri.toUri(), flags(it)) }
            GrantMaintenance(released, refreshed)
        }
        saveOwned(owned)
        result
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Sound access maintenance failed (${e.javaClass.simpleName})")
        null
    }

    /** Every document a stored alarm, rule template, the alarm defaults or a ring plays; null if any is unreadable. */
    private suspend fun inUse(): Set<String>? = try {
        val rings = withTimeoutOrNull(RINGS_TIMEOUT_MILLIS) { graph.engine.observeRings().first() }
        if (rings == null) {
            Log.w(TAG, "Rings unavailable: no sound access given back")
            null
        } else {
            val templates = listOf(graph.settings.current().alarmDefaults) +
                graph.calendarRules.getAll().map { it.template } +
                graph.locationAlarms.getAll().map { it.template }
            SoundGrants.inUse(graph.alarms.getAlarms(), templates, rings)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Alarms unreadable: no sound access given back (${e.javaClass.simpleName})")
        null
    }

    private fun heldGrants(): List<HeldGrant> = app.contentResolver.persistedUriPermissions.map {
        HeldGrant(it.uri.toString(), it.isReadPermission, it.isWritePermission, it.persistedTime)
    }

    /**
     * The alarm sounds' grants. Before this record existed every read-only grant on a document
     * (not a folder) was an alarm sound — the only grants besides the backup folder — so the
     * first run takes those over.
     */
    private fun owned(): MutableSet<String> {
        val prefs = prefs()
        if (!prefs.getBoolean(KEY_SEEDED, false)) {
            val legacy = heldGrants()
                .filter { it.read && !it.write && !isFolder(it.uri) }
                .mapTo(HashSet()) { it.uri }
            prefs.edit {
                putStringSet(KEY_OWNED, legacy)
                putBoolean(KEY_SEEDED, true)
            }
            return legacy
        }
        return prefs.getStringSet(KEY_OWNED, emptySet()).orEmpty().toHashSet()
    }

    private fun saveOwned(owned: Set<String>) {
        if (owned != prefs().getStringSet(KEY_OWNED, emptySet()).orEmpty()) prefs().edit { putStringSet(KEY_OWNED, HashSet(owned)) }
    }

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun take(uri: Uri, flags: Int): Boolean = try {
        app.contentResolver.takePersistableUriPermission(uri, flags)
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "No lasting access to a document")
        false
    }

    private fun release(grant: HeldGrant): Boolean = try {
        app.contentResolver.releasePersistableUriPermission(grant.uri.toUri(), flags(grant))
        true
    } catch (e: SecurityException) {
        // Already gone.
        true
    }

    private fun flags(grant: HeldGrant): Int =
        (if (grant.read) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or (if (grant.write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)

    private fun isFolder(uri: String): Boolean = runCatching { DocumentsContract.isTreeUri(uri.toUri()) }.getOrDefault(true)

    private companion object {
        const val TAG = "AlarmClock/Alarms"
        const val PREFS = "alarms_sound_grants"
        const val KEY_OWNED = "owned"
        const val KEY_SEEDED = "seeded"
        const val RINGS_TIMEOUT_MILLIS = 2_000L

        /** One maintenance or picker addition at a time in the process (they share the grants and the record). */
        val lock = Mutex()
    }
}
