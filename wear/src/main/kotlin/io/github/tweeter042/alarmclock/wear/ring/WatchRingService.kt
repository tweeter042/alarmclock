package io.github.tweeter042.alarmclock.wear.ring

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ongoing.WatchNotifications
import io.github.tweeter042.alarmclock.wear.ui.format.WatchText
import io.github.tweeter042.alarmclock.wear.ui.theme.WatchLocale
import io.github.tweeter042.alarmclock.wear.watchGraph
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Rings the watch (foreground service, Direct-Boot aware): strong vibration in the alarm's pattern
 * (USAGE_ALARM), the optional tone, a wake lock, the full-screen ring screen and an ongoing
 * activity. It shows the ring book's sounding ring and stops by itself when nothing rings any more.
 * Unanswered rings snooze or go quiet after their ring duration (see [RingDecisions.autoTimeout]).
 * Its notification, swiped away while the ring sounds, is posted again (delete intent).
 */
class WatchRingService : LifecycleService() {

    private val graph by lazy { watchGraph() }
    private val vibrator by lazy { WatchVibrator(this) }
    private val tone by lazy { WatchTone(this) }
    private var wakeLock: PowerManager.WakeLock? = null
    private var sounding: Pair<Long, Long>? = null
    private var timeout: Job? = null
    private var foregroundId: Int? = null
    private var stopping: Job? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        lifecycleScope.launch {
            graph.store.state
                .distinctUntilChangedBy { Triple(it.rings.active, it.language, it.use24h) }
                .collect { render(it) }
        }
        lifecycleScope.launch { reposts.collect { seq -> repostNotification(seq) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // startForegroundService() needs startForeground() within seconds, whatever else happens.
        if (foregroundId == null) goForeground(PLACEHOLDER_ID, placeholder())
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        stopRinging()
        super.onDestroy()
    }

    private fun render(state: WatchState) {
        val ring = state.rings.sounding
        if (ring == null) {
            stopRinging()
            scheduleStop()
            return
        }
        stopping?.cancel()
        stopping = null
        val key = ring.seq to ring.startedAt
        val fresh = key != sounding
        if (fresh) {
            sounding = key
            startRinging(ring)
            armTimeout(ring)
        }
        goForeground(WatchNotifications.ringId(ring.seq), notification(state, ring))
        if (fresh) showScreen()
    }

    /**
     * The user swiped ring [seq]'s notification away while it rings ([WatchEngine.ringNotificationRemoved]
     * checked that): posted again, with its full-screen intent, and the ring screen is brought back
     * where Android allows it. Only for the ring that still sounds.
     */
    private fun repostNotification(seq: Long) {
        val state = graph.latest() ?: return
        val ring = state.rings.sounding?.takeIf { it.seq == seq } ?: return
        goForeground(WatchNotifications.ringId(ring.seq), notification(state, ring))
        showScreen()
    }

    // --- sound and vibration --------------------------------------------------------------------------

    private fun startRinging(ring: WatchRing) {
        WatchLog.ring.i("Ringing ${ring.key.kind} from ${ring.origin}")
        // Awake until the ring's own timeout (it snoozes or goes quiet then), with a margin.
        acquireWakeLock((RingDecisions.autoTimeoutAt(ring) - graph.clock.now() + WAKE_LOCK_MARGIN_MILLIS).coerceIn(WAKE_LOCK_MARGIN_MILLIS, WAKE_LOCK_MAX_MILLIS))
        vibrator.stop()
        vibrator.start(ring.vibration)
        tone.stop()
        if (ring.sound) tone.start()
    }

    /**
     * Stops shortly after the last ring ended, unless another one starts meanwhile (a queued ring,
     * the phone's next message). From the moment it gives up, a new ring starts a fresh service.
     */
    private fun scheduleStop() {
        if (stopping?.isActive == true) return
        stopping = lifecycleScope.launch {
            delay(STOP_DELAY_MILLIS)
            if (graph.latest()?.rings?.sounding != null) return@launch
            WatchLog.ring.i("Nothing rings any more")
            isRunning = false
            ServiceCompat.stopForeground(this@WatchRingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            foregroundId = null
            stopSelf()
        }
    }

    private fun stopRinging() {
        timeout?.cancel()
        timeout = null
        sounding = null
        vibrator.stop()
        tone.stop()
        releaseWakeLock()
    }

    private fun armTimeout(ring: WatchRing) {
        timeout?.cancel()
        timeout = lifecycleScope.launch {
            delay((RingDecisions.autoTimeoutAt(ring) - graph.clock.now()).coerceAtLeast(0L))
            graph.engine.autoTimeout(ring.seq)
        }
    }

    private fun acquireWakeLock(millis: Long) {
        releaseWakeLock()
        wakeLock = runCatching {
            getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
                ?.apply {
                    setReferenceCounted(false)
                    acquire(millis)
                }
        }.getOrNull()
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    // --- screen and notification ----------------------------------------------------------------------

    private fun showScreen() {
        // Usually the full-screen intent opens the ring screen; starting it directly helps when the
        // watch is awake and Android allows it (otherwise this is ignored).
        runCatching { startActivity(WatchRingActivity.directIntent(this)) }
    }

    private fun screenIntent(): PendingIntent =
        PendingIntent.getActivity(this, REQUEST_SCREEN, WatchRingActivity.intent(this), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun notification(state: WatchState, ring: WatchRing): Notification {
        val context = WatchLocale.localized(this, state.language)
        val text = WatchText(context)
        val title = text.ringTitle(ring)
        // The watch's own timer or a phone timer it rings (WATCH_ONLY): "+1 min" and "Stop".
        val timer = ring.origin == RingOrigin.LOCAL_TIMER || ring.key.kind == io.github.tweeter042.alarmclock.core.model.alarm.RingKind.TIMER
        val content = if (timer) {
            context.getString(R.string.wear_ring_title_timer)
        } else {
            text.clock(ring.occurrenceAt.takeIf { it > 0L } ?: ring.startedAt, state.use24h).full
        }
        val screen = screenIntent()
        val builder = NotificationCompat.Builder(context, WatchNotifications.CHANNEL_RING)
            .setSmallIcon(R.drawable.wear_ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            // Wear OS 5 / 6 let the user swipe it away while the ring keeps vibrating: it comes back.
            .setDeleteIntent(RingActionReceiver.pendingIntent(this, RingActionReceiver.ACTION_RING_REMOVED, ring.seq))
        if (RingRules.canSnooze(ring)) {
            val label = if (timer) context.getString(R.string.wear_action_add_minute) else context.getString(R.string.wear_action_snooze)
            builder.addAction(R.drawable.wear_ic_snooze, label, RingActionReceiver.pendingIntent(this, RingActionReceiver.ACTION_SNOOZE, ring.seq))
        }
        if (RingRules.missions(ring).isEmpty()) {
            val label = if (timer) context.getString(R.string.wear_action_stop) else context.getString(R.string.wear_action_dismiss)
            builder.addAction(R.drawable.wear_ic_alarm_off, label, RingActionReceiver.pendingIntent(this, RingActionReceiver.ACTION_DISMISS, ring.seq))
        } else {
            builder.addAction(R.drawable.wear_ic_alarm, context.getString(R.string.wear_action_open), screen)
        }
        OngoingActivity.Builder(context, WatchNotifications.ringId(ring.seq), builder)
            .setStaticIcon(R.drawable.wear_ic_alarm)
            .setTouchIntent(screen)
            .setStatus(Status.Builder().addTemplate(title).build())
            .setTitle(title)
            .build()
            .apply(context)
        return builder.build()
    }

    private fun placeholder(): Notification {
        val screen = screenIntent()
        return NotificationCompat.Builder(this, WatchNotifications.CHANNEL_RING)
            .setSmallIcon(R.drawable.wear_ic_notification)
            .setContentTitle(getString(R.string.wear_ring_title_alarm))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .build()
    }

    private fun goForeground(id: Int, notification: Notification) {
        val previous = foregroundId
        try {
            // systemExempted (API 34+): alarm apps holding USE_EXACT_ALARM; ignored on API 33.
            @SuppressLint("InlinedApi")
            val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
            ServiceCompat.startForeground(this, id, notification, type)
        } catch (t: Throwable) {
            WatchLog.ring.w("systemExempted foreground refused; using mediaPlayback", t)
            try {
                ServiceCompat.startForeground(this, id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } catch (t2: Throwable) {
                WatchLog.ring.e("Could not go foreground; posting the ring notification", t2)
                post(id, notification)
            }
        }
        foregroundId = id
        if (previous != null && previous != id) NotificationManagerCompat.from(this).cancel(previous)
    }

    @SuppressLint("MissingPermission")
    private fun post(id: Int, notification: Notification) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(this).notify(id, notification)
        }
    }

    companion object {
        /** True while the service runs and watches the rings (the engine starts it otherwise). */
        @Volatile
        var isRunning: Boolean = false
            private set

        private const val PLACEHOLDER_ID = WatchNotifications.ID_RING_STARTING
        private const val REQUEST_SCREEN = 51
        private const val WAKE_LOCK_TAG = "AlarmClock:WatchRing"
        private const val WAKE_LOCK_MARGIN_MILLIS = 2 * 60_000L
        private const val WAKE_LOCK_MAX_MILLIS = 65 * 60_000L
        private const val STOP_DELAY_MILLIS = 1_500L

        fun startIntent(context: Context): Intent = Intent(context, WatchRingService::class.java)

        private val reposts = MutableSharedFlow<Long>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        /** The running service posts ring [seq]'s notification again (see [repostNotification]). */
        fun repost(seq: Long) {
            reposts.tryEmit(seq)
        }
    }
}
