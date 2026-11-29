package io.github.tweeter042.alarmclock.feature.integrations.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A position on Earth. */
data class Coordinates(val latitude: Double, val longitude: Double, val accuracyMeters: Float? = null) {
    /** Great-circle distance in metres (haversine). */
    fun distanceTo(other: Coordinates): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(other.latitude - latitude)
        val dLon = Math.toRadians(other.longitude - longitude)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(latitude)) * cos(Math.toRadians(other.latitude)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

/** The device position (weather in DEVICE mode, "use current location" for location alarms). */
interface DeviceLocator {
    /** Coarse or fine location is granted. */
    fun hasPermission(): Boolean

    /** Fine (precise) location is granted. */
    fun hasPrecisePermission(): Boolean

    /** Location services are switched on. */
    fun isLocationEnabled(): Boolean

    /** A fresh fix, or null (no permission, location off, no fix within [timeoutMillis]). */
    suspend fun currentLocation(timeoutMillis: Long, precise: Boolean = false): Coordinates?

    /** The most recent position any provider knows, or null. */
    suspend fun lastKnown(): Coordinates?
}

/** [DeviceLocator] on the platform LocationManager (fused provider first, no Play services needed). */
class AndroidDeviceLocator(context: Context) : DeviceLocator {
    private val appContext = context.applicationContext ?: context
    private val manager: LocationManager? get() = appContext.getSystemService(LocationManager::class.java)

    override fun hasPermission(): Boolean = granted(Manifest.permission.ACCESS_COARSE_LOCATION) || hasPrecisePermission()

    override fun hasPrecisePermission(): Boolean = granted(Manifest.permission.ACCESS_FINE_LOCATION)

    override fun isLocationEnabled(): Boolean = runCatching { manager?.isLocationEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(timeoutMillis: Long, precise: Boolean): Coordinates? {
        if (!hasPermission()) return null
        val manager = manager ?: return null
        if (!isLocationEnabled()) return null
        val provider = providers(manager, precise).firstOrNull() ?: return null
        return withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { runCatching { signal.cancel() } }
                try {
                    manager.getCurrentLocation(provider, signal, DirectExecutor) { location: Location? ->
                        if (cont.isActive) cont.resume(location?.toCoordinates())
                    }
                } catch (e: SecurityException) {
                    if (cont.isActive) cont.resume(null)
                } catch (e: IllegalArgumentException) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun lastKnown(): Coordinates? {
        if (!hasPermission()) return null
        val manager = manager ?: return null
        return providers(manager, precise = false)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.toCoordinates()
    }

    /** Enabled providers usable with the granted permission, best first. */
    private fun providers(manager: LocationManager, precise: Boolean): List<String> {
        val fine = hasPrecisePermission()
        val order = if (precise && fine) {
            listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        } else {
            listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        }
        return order.filter { provider ->
            (provider != LocationManager.GPS_PROVIDER || fine) &&
                runCatching { manager.hasProvider(provider) && manager.isProviderEnabled(provider) }.getOrDefault(false)
        }
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    private fun Location.toCoordinates() = Coordinates(latitude, longitude, if (hasAccuracy()) accuracy else null)

    private object DirectExecutor : Executor {
        override fun execute(command: Runnable) = command.run()
    }
}

/** A short, human place name for coordinates ("Pathum Wan", "Chiang Mai"), or null. */
fun interface PlaceNamer {
    suspend fun nameFor(coordinates: Coordinates, languageTag: String): String?
}

/** [PlaceNamer] on the platform Geocoder (asynchronous API, bounded). */
class GeocoderPlaceNamer(context: Context, private val timeoutMillis: Long = 4_000L) : PlaceNamer {
    private val appContext = context.applicationContext ?: context

    override suspend fun nameFor(coordinates: Coordinates, languageTag: String): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale.forLanguageTag(if (languageTag.startsWith("th", true)) "th" else "en"))
        return withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine { cont ->
                try {
                    geocoder.getFromLocation(
                        coordinates.latitude,
                        coordinates.longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull()?.let(::label))
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        },
                    )
                } catch (e: IllegalArgumentException) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private fun label(address: Address): String? =
        listOf(address.locality, address.subLocality, address.subAdminArea, address.adminArea)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
}
