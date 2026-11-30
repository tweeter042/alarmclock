package io.github.tweeter042.alarmclock.feature.connected.sunrise

import android.app.ForegroundServiceStartNotAllowedException
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.feature.connected.ConnectedNotifier
import io.github.tweeter042.alarmclock.feature.connected.connectedServices
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * A short foreground service (type specialUse, subtype "bedtime_lights") that keeps the process
 * and its network access alive for the few minutes SmartThings lights dim at bedtime (the phone
 * may doze meanwhile). It only runs [LightDimmer]; alarms never depend on it. Stop in its
 * notification leaves the lights as they are.
 */
class DimLightsService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val current = AtomicReference<Job?>(null)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val services = applicationContext.connectedServices()
        if (intent?.action == ACTION_STOP) {
            current.get()?.cancel()
            services?.dimmer?.stop()
            finish()
            return START_NOT_STICKY
        }
        // startForegroundService requires startForeground promptly, whatever happens next.
        if (!enterForeground()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val request = intent?.let(::requestOf)
        if (services == null || request == null) {
            ConnLog.w(ConnLog.SUNRISE, "Dimming service started without a request or the connected services")
            finish()
            return START_NOT_STICKY
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                services.dimmer.run(request)
            } finally {
                // A newer request replaced this one: the service goes on for it.
                if (current.compareAndSet(coroutineContext[Job], null)) finish()
            }
        }
        current.getAndSet(job)?.cancel()
        job.start()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        ConnLog.w(ConnLog.SUNRISE, "Dimming service timed out")
        current.get()?.cancel()
        finish()
    }

    override fun onDestroy() {
        // The system or the user stopped the service: stop dimming (the lights stay as they are).
        current.getAndSet(null)?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun enterForeground(): Boolean = try {
        val stop = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, DimLightsService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = ConnectedNotifier(this).dimming(stop)
        ServiceCompat.startForeground(this, ConnectedNotifier.ID_DIMMING, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        true
    } catch (e: ForegroundServiceStartNotAllowedException) {
        ConnLog.w(ConnLog.SUNRISE, "Foreground start not allowed", e)
        false
    } catch (e: RuntimeException) {
        ConnLog.w(ConnLog.SUNRISE, "Foreground start failed", e)
        false
    }

    private fun finish() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    companion object {
        const val ACTION_START = "io.github.tweeter042.alarmclock.feature.connected.action.DIM_START"
        const val ACTION_STOP = "io.github.tweeter042.alarmclock.feature.connected.action.DIM_STOP"
        const val EXTRA_DEVICE_IDS = "device_ids"
        const val EXTRA_PERCENT = "percent"
        const val EXTRA_MINUTES = "minutes"
        private const val REQUEST_STOP = 0x5E31

        /** The request an intent of [start] carries; null if it carries none. */
        internal fun requestOf(intent: Intent): DimRequest? {
            val ids = intent.getStringArrayExtra(EXTRA_DEVICE_IDS)?.filter { it.isNotBlank() }?.distinct().orEmpty()
            val percent = intent.getIntExtra(EXTRA_PERCENT, -1)
            val minutes = intent.getIntExtra(EXTRA_MINUTES, -1)
            if (ids.isEmpty() || percent !in 1..100 || minutes !in 1..DimRequest.MAX_MINUTES) return null
            return DimRequest(ids, percent, minutes)
        }

        /** Starts the dimming service. False if Android did not allow the start (the caller falls back). */
        internal fun start(context: Context, request: DimRequest): Boolean {
            val intent = Intent(context, DimLightsService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_DEVICE_IDS, request.deviceIds.toTypedArray())
                .putExtra(EXTRA_PERCENT, request.percent)
                .putExtra(EXTRA_MINUTES, request.minutes)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: ForegroundServiceStartNotAllowedException) {
                ConnLog.w(ConnLog.SUNRISE, "Dimming service start not allowed", e)
                false
            } catch (e: IllegalStateException) {
                ConnLog.w(ConnLog.SUNRISE, "Dimming service start failed", e)
                false
            } catch (e: SecurityException) {
                ConnLog.w(ConnLog.SUNRISE, "Dimming service start refused", e)
                false
            }
        }
    }
}
