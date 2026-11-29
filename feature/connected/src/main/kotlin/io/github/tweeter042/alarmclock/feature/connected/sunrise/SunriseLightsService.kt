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
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.feature.connected.ConnectedNotifier
import io.github.tweeter042.alarmclock.feature.connected.connectedServices
import io.github.tweeter042.alarmclock.feature.connected.internal.ConnLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * A short foreground service (type specialUse, subtype "sunrise_lights") that keeps the process
 * and its network access alive while SmartThings lights brighten before an alarm (the phone is
 * usually in Doze then). It only runs [SunriseLights]; ringing never depends on it.
 */
class SunriseLightsService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = ConcurrentHashMap<Long, Job>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val services = applicationContext.connectedServices()
        if (intent?.action == ACTION_STOP) {
            services?.sunrise?.stopAll()
            finish()
            return START_NOT_STICKY
        }
        val alarmId = intent?.getLongExtra(EXTRA_ALARM_ID, 0L) ?: 0L
        val occurrenceAt = intent?.getLongExtra(EXTRA_OCCURRENCE_AT, 0L) ?: 0L
        val lights = intent?.getIntExtra(EXTRA_LIGHTS, 1) ?: 1
        val region = services?.settingsSnapshot?.value?.region ?: RegionSettings()
        // startForegroundService requires startForeground promptly, whatever happens next.
        if (!enterForeground(occurrenceAt, lights, region)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (services == null || alarmId <= 0L) {
            ConnLog.w(ConnLog.SUNRISE, "Sunrise service started without the connected services")
            finish()
            return START_NOT_STICKY
        }
        if (running[alarmId]?.isActive == true) return START_NOT_STICKY
        running[alarmId] = scope.launch {
            try {
                services.sunrise.run(alarmId, occurrenceAt)
            } finally {
                running.remove(alarmId)
                if (running.isEmpty()) finish()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        ConnLog.w(ConnLog.SUNRISE, "Sunrise service timed out")
        applicationContext.connectedServices()?.sunrise?.stopAll()
        finish()
    }

    override fun onDestroy() {
        // The system or the user stopped the service: stop the ramp (lights stay as they are).
        running.keys.forEach { id -> applicationContext.connectedServices()?.sunrise?.stop(id) }
        scope.cancel()
        super.onDestroy()
    }

    private fun enterForeground(occurrenceAt: Long, lights: Int, region: RegionSettings): Boolean = try {
        val stop = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, SunriseLightsService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = ConnectedNotifier(this).sunrise(occurrenceAt, lights, region, stop)
        ServiceCompat.startForeground(this, ConnectedNotifier.ID_SUNRISE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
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
        const val ACTION_START = "io.github.tweeter042.alarmclock.feature.connected.action.SUNRISE_START"
        const val ACTION_STOP = "io.github.tweeter042.alarmclock.feature.connected.action.SUNRISE_STOP"
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_OCCURRENCE_AT = "occurrence_at"
        const val EXTRA_LIGHTS = "lights"
        private const val REQUEST_STOP = 0x5E30

        /** Starts the ramp service. False if Android did not allow the start (the caller falls back). */
        fun start(context: Context, alarmId: Long, occurrenceAt: Long, lights: Int): Boolean {
            val intent = Intent(context, SunriseLightsService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_ALARM_ID, alarmId)
                .putExtra(EXTRA_OCCURRENCE_AT, occurrenceAt)
                .putExtra(EXTRA_LIGHTS, lights)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: ForegroundServiceStartNotAllowedException) {
                ConnLog.w(ConnLog.SUNRISE, "Sunrise service start not allowed", e)
                false
            } catch (e: IllegalStateException) {
                ConnLog.w(ConnLog.SUNRISE, "Sunrise service start failed", e)
                false
            } catch (e: SecurityException) {
                ConnLog.w(ConnLog.SUNRISE, "Sunrise service start refused", e)
                false
            }
        }
    }
}
