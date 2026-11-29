package io.github.tweeter042.alarmclock.feature.integrations.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import io.github.tweeter042.alarmclock.feature.integrations.common.OfflineException
import io.github.tweeter042.alarmclock.feature.integrations.common.ServerException
import io.github.tweeter042.alarmclock.feature.integrations.common.TimeoutException
import io.github.tweeter042.alarmclock.feature.integrations.location.GeofenceRegistrar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Periodic background jobs of the integrations (WorkManager). WorkManager keeps its database in
 * credential-encrypted storage, so jobs are only enqueued once the user has unlocked the phone;
 * nothing on the ring path depends on them.
 */
object IntegrationsWork {
    const val WEATHER_WORK = "integ-weather-refresh"
    const val GEOFENCE_WORK = "integ-geofence-repair"

    private val log = IntegLog.integrations

    fun isUserUnlocked(context: Context): Boolean =
        runCatching { context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true }.getOrDefault(true)

    /** Every 3 h with a network connection while weather is on; cancelled otherwise. */
    fun scheduleWeather(context: Context, enabled: Boolean) = withWorkManager(context) { wm ->
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(3, TimeUnit.HOURS, 30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(WEATHER_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            wm.cancelUniqueWork(WEATHER_WORK)
        }
    }

    /**
     * Re-registers the geofences every 6 h while any location alarm is on: the system drops them
     * when location is switched off, and there is no broadcast an app may receive when it comes back.
     */
    fun scheduleGeofenceRepair(context: Context, enabled: Boolean) = withWorkManager(context) { wm ->
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<GeofenceRepairWorker>(6, TimeUnit.HOURS, 1, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(GEOFENCE_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            wm.cancelUniqueWork(GEOFENCE_WORK)
        }
    }

    /**
     * Work that needs an unlocked phone: geofence registration and the periodic jobs. Run at app
     * start (when unlocked), after the first unlock and after boot / app updates.
     */
    suspend fun onUnlocked(context: Context, graph: AppGraph, reason: String) {
        val app = context.applicationContext ?: context
        val settings = runCatching { graph.settings.current() }.getOrNull()
        scheduleWeather(app, settings?.weather?.enabled ?: true)
        val alarms = runCatching { graph.locationAlarms.getAll() }.getOrDefault(emptyList())
        scheduleGeofenceRepair(app, alarms.any { it.enabled })
        GeofenceRegistrar.create(app, graph.locationAlarms).sync(reason)
    }

    private inline fun withWorkManager(context: Context, block: (WorkManager) -> Unit) {
        if (!isUserUnlocked(context)) return
        try {
            block(WorkManager.getInstance(context.applicationContext ?: context))
        } catch (e: IllegalStateException) {
            log.w("WorkManager unavailable", e)
        }
    }
}

/** Keeps the cached weather fresh for the ring screen and the briefing. */
class WeatherRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = runCatching { applicationContext.appGraph() }.getOrNull() ?: return Result.success()
        val settings = runCatching { graph.settings.current() }.getOrNull() ?: return Result.retry()
        if (!settings.weather.enabled) return Result.success()
        val outcome = graph.weather.refresh(force = false)
        val error = outcome.exceptionOrNull() ?: return Result.success()
        IntegLog.weather.w("Periodic refresh failed", error)
        return if (error.isTransient() && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
    }

    private fun Throwable.isTransient() = this is OfflineException || this is TimeoutException || (this is ServerException && code >= 500)

    private companion object {
        const val MAX_RETRIES = 3
    }
}

/** Periodic geofence re-registration (see [IntegrationsWork.scheduleGeofenceRepair]). */
class GeofenceRepairWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = runCatching { applicationContext.appGraph() }.getOrNull() ?: return Result.success()
        GeofenceRegistrar.create(applicationContext, graph.locationAlarms).sync("periodic repair")
        return Result.success()
    }
}

/**
 * After boot (BOOT_COMPLETED arrives once the user has unlocked) and app updates: geofences are
 * gone after a reboot, so they are registered again, and the periodic jobs are ensured.
 */
class IntegrationsBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reason = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> "boot"
            Intent.ACTION_MY_PACKAGE_REPLACED -> "app updated"
            else -> return
        }
        val graph = runCatching { context.appGraph() }.getOrNull() ?: return
        val app = context.applicationContext ?: context
        val pending = goAsync()
        graph.appScope.launch {
            try {
                withTimeoutOrNull(BUDGET_MILLIS) { IntegrationsWork.onUnlocked(app, graph, reason) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                IntegLog.integrations.e("Start after $reason failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val BUDGET_MILLIS = 9_000L
    }
}
