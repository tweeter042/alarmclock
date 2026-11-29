package io.github.tweeter042.alarmclock.feature.integrations.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import io.github.tweeter042.alarmclock.core.model.entity.GeofenceTrigger
import io.github.tweeter042.alarmclock.core.model.repository.LocationAlarmRepository
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegrationClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** The geofencing API (Play services in the app, a fake in tests). */
interface GeofenceApi {
    /** Adds or replaces the geofences (same request id = replaced). */
    suspend fun add(specs: List<GeofenceSpec>)

    suspend fun remove(requestIds: List<String>)

    /** Removes every geofence of this app. */
    suspend fun removeAll()
}

/** What the platform allows right now. */
interface GeofenceEnvironment {
    /** Precise location and "Allow all the time" are both granted. */
    fun canGeofence(): Boolean
    fun isLocationEnabled(): Boolean
}

/**
 * Keeps the registered geofences equal to the enabled location alarms. Called at app start,
 * after boot / app update, after every change of the location alarms, after the permission flow
 * and by the periodic repair job. Safe to call often (idempotent); calls are serialized.
 */
class GeofenceRegistrar(
    private val repository: LocationAlarmRepository,
    private val api: GeofenceApi,
    private val environment: GeofenceEnvironment,
    private val state: LocationAlarmState,
    private val clock: IntegrationClock = IntegrationClock.System,
) {
    private val log = IntegLog.location

    suspend fun sync(reason: String): GeofenceStatus = lock.withLock {
        val status = try {
            syncLocked()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            log.w("Geofence registration failed (${e.statusCode})")
            GeofenceStatus(GeofenceState.ERROR, errorCode = e.statusCode)
        } catch (e: Exception) {
            log.w("Geofence registration failed", e)
            GeofenceStatus(GeofenceState.ERROR, errorCode = CommonStatusCodes.ERROR)
        }.copy(updatedAt = clock.now())
        state.setStatus(status)
        log.i("Geofences synced ($reason): ${status.state}, ${status.registered} registered")
        status
    }

    private suspend fun syncLocked(): GeofenceStatus {
        val specs = LocationAlarmRules.specs(repository.getAll())
        val previous = state.registeredIds()
        if (specs.isEmpty()) {
            if (previous.isNotEmpty()) removeQuietly(previous.toList())
            state.setRegisteredIds(emptySet())
            return GeofenceStatus(GeofenceState.IDLE)
        }
        if (!environment.canGeofence()) {
            if (previous.isNotEmpty()) removeQuietly(previous.toList())
            state.setRegisteredIds(emptySet())
            return GeofenceStatus(GeofenceState.NEEDS_PERMISSION)
        }
        if (!environment.isLocationEnabled()) {
            // The system has dropped the geofences; they are added again once location is back on.
            state.setRegisteredIds(emptySet())
            return GeofenceStatus(GeofenceState.LOCATION_OFF)
        }
        api.add(specs)
        val ids = specs.mapTo(HashSet()) { it.requestId }
        val stale = previous - ids
        if (stale.isNotEmpty()) removeQuietly(stale.toList())
        state.setRegisteredIds(ids)
        return GeofenceStatus(GeofenceState.ACTIVE, registered = specs.size)
    }

    private suspend fun removeQuietly(ids: List<String>) {
        try {
            api.remove(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w("Removing geofences failed", e)
        }
    }

    companion object {
        /** Serializes registrations across instances (UI, receivers, workers share the process). */
        private val lock = Mutex()

        /** The registrar for the real platform. */
        fun create(context: Context, repository: LocationAlarmRepository): GeofenceRegistrar {
            val app = context.applicationContext ?: context
            return GeofenceRegistrar(repository, PlayGeofenceApi(app), PlatformGeofenceEnvironment(app), LocationAlarmState(app))
        }
    }
}

/** Location permission checks used by the registrar and the permission flow. */
object LocationPermissions {
    fun hasPrecise(context: Context): Boolean = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasApproximate(context: Context): Boolean = granted(context, Manifest.permission.ACCESS_COARSE_LOCATION) || hasPrecise(context)

    fun hasBackground(context: Context): Boolean = granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    fun canGeofence(context: Context): Boolean = hasPrecise(context) && hasBackground(context)

    fun isLocationEnabled(context: Context): Boolean =
        runCatching { context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true }.getOrDefault(false)

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

internal class PlatformGeofenceEnvironment(private val context: Context) : GeofenceEnvironment {
    override fun canGeofence(): Boolean = LocationPermissions.canGeofence(context)
    override fun isLocationEnabled(): Boolean = LocationPermissions.isLocationEnabled(context)
}

/** [GeofenceApi] on Play services' GeofencingClient. */
internal class PlayGeofenceApi(private val context: Context) : GeofenceApi {
    private val client by lazy { LocationServices.getGeofencingClient(context) }

    @SuppressLint("MissingPermission") // checked by GeofenceEnvironment.canGeofence before every add
    override suspend fun add(specs: List<GeofenceSpec>) {
        val request = GeofencingRequest.Builder()
            // No initial trigger: being inside the circle already (e.g. at home while setting up
            // the "leaving home" alarm, or after a reboot) must not ring.
            .setInitialTrigger(0)
            .addGeofences(specs.map(::toGeofence))
            .build()
        withTimeoutOrNull(TIMEOUT_MILLIS) { client.addGeofences(request, pendingIntent(context)).await() }
            ?: throw ApiException(Status(CommonStatusCodes.TIMEOUT))
    }

    override suspend fun remove(requestIds: List<String>) {
        if (requestIds.isEmpty()) return
        withTimeoutOrNull(TIMEOUT_MILLIS) { client.removeGeofences(requestIds).await() }
    }

    override suspend fun removeAll() {
        withTimeoutOrNull(TIMEOUT_MILLIS) { client.removeGeofences(pendingIntent(context)).await() }
    }

    private fun toGeofence(spec: GeofenceSpec): Geofence = Geofence.Builder()
        .setRequestId(spec.requestId)
        .setCircularRegion(spec.latitude, spec.longitude, spec.radiusMeters)
        .setExpirationDuration(Geofence.NEVER_EXPIRE)
        .setTransitionTypes(
            when (spec.trigger) {
                GeofenceTrigger.ENTER -> Geofence.GEOFENCE_TRANSITION_ENTER
                GeofenceTrigger.EXIT -> Geofence.GEOFENCE_TRANSITION_EXIT
            },
        )
        .build()

    companion object {
        private const val TIMEOUT_MILLIS = 15_000L
        private const val REQUEST_CODE = 0x6E0F

        /** The broadcast Play services sends transitions to (mutable: it adds the event extras). */
        fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, GeofenceBroadcastReceiver::class.java).setAction(GeofenceBroadcastReceiver.ACTION_TRANSITION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }
}
