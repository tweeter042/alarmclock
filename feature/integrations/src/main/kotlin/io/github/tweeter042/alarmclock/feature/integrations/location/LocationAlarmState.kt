package io.github.tweeter042.alarmclock.feature.integrations.location

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Outcome of the last geofence registration, shown on the location alarms screen. */
enum class GeofenceState {
    /** Nothing to register (no enabled location alarm). */
    IDLE,
    /** Every enabled alarm is registered. */
    ACTIVE,
    /** Precise location and/or "Allow all the time" is missing. */
    NEEDS_PERMISSION,
    /** Location services are off (the system drops all geofences then). */
    LOCATION_OFF,
    /** Play services refused the registration (see [GeofenceStatus.errorCode]). */
    ERROR,
}

data class GeofenceStatus(
    val state: GeofenceState,
    val registered: Int = 0,
    /** GeofenceStatusCodes value of the last failure. */
    val errorCode: Int? = null,
    val updatedAt: Long = 0L,
)

/**
 * Small persistent state of the location alarms in device-protected preferences: when each
 * alarm last rang (cooldown), which geofences are registered, and the last registration status.
 * Instances are cheap; all of them share the same preferences file.
 */
class LocationAlarmState(context: Context) {
    private val prefs: SharedPreferences = (context.applicationContext ?: context)
        .createDeviceProtectedStorageContext()
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun lastRungAt(id: Long): Long? = prefs.getLong(rungKey(id), -1L).takeIf { it >= 0L }

    fun markRung(id: Long, at: Long) = prefs.edit { putLong(rungKey(id), at) }

    fun forget(id: Long) = prefs.edit { remove(rungKey(id)) }

    fun registeredIds(): Set<String> = prefs.getStringSet(KEY_REGISTERED, emptySet()).orEmpty().toSet()

    fun setRegisteredIds(ids: Set<String>) = prefs.edit { putStringSet(KEY_REGISTERED, ids) }

    fun status(): GeofenceStatus {
        val state = prefs.getString(KEY_STATE, null)?.let { name -> GeofenceState.entries.firstOrNull { it.name == name } } ?: GeofenceState.IDLE
        return GeofenceStatus(
            state = state,
            registered = prefs.getInt(KEY_COUNT, 0),
            errorCode = prefs.getInt(KEY_ERROR, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            updatedAt = prefs.getLong(KEY_UPDATED, 0L),
        )
    }

    fun setStatus(status: GeofenceStatus) = prefs.edit {
        putString(KEY_STATE, status.state.name)
        putInt(KEY_COUNT, status.registered)
        if (status.errorCode != null) putInt(KEY_ERROR, status.errorCode) else remove(KEY_ERROR)
        putLong(KEY_UPDATED, status.updatedAt)
    }

    /** [status] now and after every change. */
    fun observeStatus(): Flow<GeofenceStatus> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_STATE || key == KEY_COUNT || key == KEY_ERROR || key == KEY_UPDATED) trySend(status())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(status())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    private fun rungKey(id: Long) = "rung_$id"

    private companion object {
        const val PREFS = "integ_location_alarms"
        const val KEY_REGISTERED = "registered_ids"
        const val KEY_STATE = "status_state"
        const val KEY_COUNT = "status_count"
        const val KEY_ERROR = "status_error"
        const val KEY_UPDATED = "status_updated"
    }
}
