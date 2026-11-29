package io.github.tweeter042.alarmclock.wear.smartwake

import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.ongoing.WatchNotifications
import io.github.tweeter042.alarmclock.wear.schedule.SmartWakeTarget
import io.github.tweeter042.alarmclock.wear.ui.format.WatchText
import io.github.tweeter042.alarmclock.wear.ui.theme.WatchLocale
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Smart wake (foreground service, type health): from the start of an alarm's window until the
 * alarm time it reads motion in 30-s epochs, plus heart rate when allowed, and lets
 * [SleepPhaseDetector] decide when the sleeper is in light sleep. Then the watch rings and tells
 * the phone (WatchEngine.smartWakeDetected). Sensors run only inside the window and stop as soon
 * as it ends, rings or the alarm changes.
 */
class SmartWakeService : LifecycleService() {

    private val graph by lazy { watchGraph() }
    private var target: SmartWakeTarget? = null
    private var session: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val requested = intent?.let(::targetOf)
        val current = target
        if (requested == null) {
            if (current == null) {
                goForeground(null)
                finish()
            }
            return START_NOT_STICKY
        }
        goForeground(requested)
        if (requested == current && session?.isActive == true) return START_REDELIVER_INTENT
        session?.cancel()
        target = requested
        session = lifecycleScope.launch { monitor(requested) }
        return START_REDELIVER_INTENT
    }

    private suspend fun monitor(target: SmartWakeTarget) {
        val engine = graph.engine
        val heartRate = SmartWakePermissions.heartRateGranted(this)
        if (!engine.smartWakeStarted(target, heartRate)) {
            WatchLog.smartWake.i("Window not needed any more")
            finish()
            return
        }
        val epochs = Channel<Epoch>(Channel.UNLIMITED)
        val sensors = SmartWakeSensors(this, heartRate) { epochs.trySend(it) }
        val left = target.occurrenceAt - graph.clock.now()
        if (!sensors.start(left)) {
            WatchLog.smartWake.w("No accelerometer: the alarm rings at its time")
            engine.smartWakeEnded(target)
            finish()
            return
        }
        val heartbeat = lifecycleScope.launch {
            while (true) {
                delay(HEARTBEAT_MILLIS)
                if (!engine.smartWakeHeartbeat(target)) epochs.close()
            }
        }
        var detected = false
        try {
            val detector = SleepPhaseDetector()
            val history = ArrayList<Epoch>()
            withTimeoutOrNull(left.coerceAtLeast(0L)) {
                for (epoch in epochs) {
                    history += epoch
                    if (!engine.smartWakeHeartbeat(target)) break
                    val decision = detector.evaluate(history)
                    if (decision is SleepPhaseDetector.Decision.Wake) {
                        WatchLog.smartWake.i("Light sleep (${decision.reason}) after ${history.size} epochs")
                        detected = true
                        engine.smartWakeDetected(target, decision.reason)
                        break
                    }
                }
            }
        } finally {
            heartbeat.cancel()
            sensors.stop()
        }
        if (!detected) engine.smartWakeEnded(target)
        finish()
    }

    private fun finish() {
        target = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun goForeground(target: SmartWakeTarget?) {
        val notification = notification(target)
        try {
            // On API 33 the health type bit is simply not checked (declared in the manifest).
            @SuppressLint("InlinedApi")
            val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            ServiceCompat.startForeground(this, WatchNotifications.ID_SMART_WAKE, notification, type)
        } catch (t: Throwable) {
            WatchLog.smartWake.e("Smart wake could not go foreground", t)
        }
    }

    private fun notification(target: SmartWakeTarget?): Notification {
        val state = graph.snapshot.value
        val language = state?.language ?: "en"
        val context = WatchLocale.localized(this, language)
        val title = context.getString(R.string.wear_channel_smart_wake)
        val text = target?.let { context.getString(R.string.wear_smart_wake_notification, WatchText(context).clock(it.occurrenceAt, state?.use24h ?: true).full) }
        val touch = WatchNotifications.openApp(context, null, REQUEST_OPEN)
        val builder = NotificationCompat.Builder(context, WatchNotifications.CHANNEL_SMART_WAKE)
            .setSmallIcon(R.drawable.wear_ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(touch)
        OngoingActivity.Builder(context, WatchNotifications.ID_SMART_WAKE, builder)
            .setStaticIcon(R.drawable.wear_ic_nap)
            .setTouchIntent(touch)
            .setStatus(Status.Builder().addTemplate(title).build())
            .setTitle(title)
            .build()
            .apply(context)
        return builder.build()
    }

    private fun targetOf(intent: Intent): SmartWakeTarget? {
        val alarmId = intent.getLongExtra(EXTRA_ALARM, 0L)
        val occurrenceAt = intent.getLongExtra(EXTRA_OCCURRENCE, 0L)
        val windowStartAt = intent.getLongExtra(EXTRA_WINDOW_START, 0L)
        if (alarmId == 0L || occurrenceAt == 0L) return null
        return SmartWakeTarget(alarmId, occurrenceAt, windowStartAt)
    }

    companion object {
        private const val EXTRA_ALARM = "alarm"
        private const val EXTRA_OCCURRENCE = "occurrence"
        private const val EXTRA_WINDOW_START = "window_start"
        private const val REQUEST_OPEN = 61
        private const val HEARTBEAT_MILLIS = 60_000L

        fun startIntent(context: Context, target: SmartWakeTarget): Intent = Intent(context, SmartWakeService::class.java)
            .putExtra(EXTRA_ALARM, target.alarmId)
            .putExtra(EXTRA_OCCURRENCE, target.occurrenceAt)
            .putExtra(EXTRA_WINDOW_START, target.windowStartAt)
    }
}
