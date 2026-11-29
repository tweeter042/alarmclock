package io.github.tweeter042.alarmclock.wear.ongoing

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import io.github.tweeter042.alarmclock.wear.R
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.clock.StopwatchLogic
import io.github.tweeter042.alarmclock.wear.clock.StopwatchNow
import io.github.tweeter042.alarmclock.wear.clock.TimerStatus
import io.github.tweeter042.alarmclock.wear.data.WatchState
import io.github.tweeter042.alarmclock.wear.ring.RingActionReceiver
import io.github.tweeter042.alarmclock.wear.ring.RingPhase
import io.github.tweeter042.alarmclock.wear.ring.RingRules
import io.github.tweeter042.alarmclock.wear.sync.PhoneTimers
import io.github.tweeter042.alarmclock.wear.ui.Routes
import io.github.tweeter042.alarmclock.wear.ui.format.WatchText
import io.github.tweeter042.alarmclock.wear.ui.theme.WatchLocale

/**
 * Ongoing notifications (Wear Ongoing Activities, shown on the watch face) for running timers and
 * the stopwatch, plus plain notifications for snoozed rings and the watch's own nap, each with the
 * action that ends it (none for a snoozed ring with missions: they cannot be skipped), and one for
 * every phone timer that is up ([PhoneTimers.alerts]: one short vibration from its channel, Stop
 * and +1 min sent to the phone). Re-posted only when what they show changes.
 */
class OngoingNotifier(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val manager = NotificationManagerCompat.from(appContext)

    @Volatile private var lastKey: Any? = null

    private data class Key(
        val timers: List<Any>,
        val stopwatch: Any,
        val snoozed: List<Triple<Long, Long?, Boolean>>,
        val nap: Pair<Long, Boolean>?,
        val phoneTimers: List<Any>,
        val language: String,
        val use24h: Boolean,
    )

    fun refresh(state: WatchState) {
        val key = Key(
            timers = state.timers.map { Triple(it.id, it.status, it.endAt ?: it.remainingMillis) },
            stopwatch = Triple(state.stopwatch.running, state.stopwatch.startedAtWall, state.stopwatch.accumulatedMillis),
            snoozed = state.rings.active.filter { it.phase == RingPhase.SNOOZED }.map { Triple(it.seq, it.snoozedUntil, RingRules.missions(it).isEmpty()) },
            nap = state.nap?.let { it.until to it.phoneNap },
            phoneTimers = PhoneTimers.alerts(state).map { Triple(it.id, it.endAt, it.label) },
            language = state.language,
            use24h = state.use24h,
        )
        if (key == lastKey || !canPost()) return
        lastKey = key
        val context = WatchLocale.localized(appContext, state.language)
        val text = WatchText(context)
        runCatching { timers(context, text, state) }.onFailure { WatchLog.clock.w("Timer notification failed", it) }
        runCatching { stopwatch(context, state) }.onFailure { WatchLog.clock.w("Stopwatch notification failed", it) }
        runCatching { snoozed(context, text, state) }.onFailure { WatchLog.ring.w("Snooze notification failed", it) }
        runCatching { nap(context, text, state) }.onFailure { WatchLog.ring.w("Nap notification failed", it) }
        runCatching { phoneTimers(context, text, state) }.onFailure { WatchLog.clock.w("Phone timer notification failed", it) }
    }

    /**
     * A notification for every phone timer that is up; removed once it is not (stopped, +1 min,
     * deleted on the phone, phone out of reach), also those an earlier process posted. Posted once
     * per ring: the channel vibrates once, updates stay silent (only-alert-once).
     */
    private fun phoneTimers(context: Context, text: WatchText, state: WatchState) {
        val alerts = PhoneTimers.alerts(state)
        val keep = alerts.map { notificationId(it.id) }.toSet()
        activeIds(WatchNotifications.TAG_PHONE_TIMER).filterNot { it in keep }.forEach { manager.cancel(WatchNotifications.TAG_PHONE_TIMER, it) }
        alerts.forEach { timer ->
            val name = timer.label.ifBlank { context.getString(R.string.wear_phone_timer_default_label, text.durationWords(timer.durationMillis)) }
            val builder = NotificationCompat.Builder(context, WatchNotifications.CHANNEL_PHONE_TIMERS)
                .setSmallIcon(R.drawable.wear_ic_notification)
                .setContentTitle(context.getString(R.string.wear_ring_title_timer))
                .setContentText(context.getString(R.string.wear_phone_timer_done, name))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setContentIntent(WatchNotifications.openApp(context, Routes.TIMERS, REQUEST_PHONE_TIMERS))
                .addAction(
                    R.drawable.wear_ic_alarm_off,
                    context.getString(R.string.wear_action_stop),
                    RingActionReceiver.pendingIntent(context, RingActionReceiver.ACTION_PHONE_TIMER_STOP, timer.id),
                )
                .addAction(
                    R.drawable.wear_ic_timer,
                    context.getString(R.string.wear_action_add_minute),
                    RingActionReceiver.pendingIntent(context, RingActionReceiver.ACTION_PHONE_TIMER_ADD_MINUTE, timer.id),
                )
            notify(WatchNotifications.TAG_PHONE_TIMER, notificationId(timer.id), builder)
        }
    }

    /** Ids of the notifications with [tag] this app shows right now. */
    private fun activeIds(tag: String): List<Int> = runCatching {
        appContext.getSystemService(NotificationManager::class.java)?.activeNotifications?.filter { it.tag == tag }?.map { it.id }.orEmpty()
    }.getOrDefault(emptyList())

    private fun notificationId(timerId: Long): Int = (timerId xor (timerId ushr 32)).toInt()

    private fun timers(context: Context, text: WatchText, state: WatchState) {
        val running = state.timers.filter { it.status == TimerStatus.RUNNING && it.endAt != null }.sortedBy { it.endAt }
        val paused = state.timers.filter { it.status == TimerStatus.PAUSED }
        val next = running.firstOrNull()
        if (next == null && paused.isEmpty()) {
            manager.cancel(WatchNotifications.ID_TIMERS)
            return
        }
        val now = System.currentTimeMillis()
        val count = running.size + paused.size
        val title = if (count > 1) context.resources.getQuantityString(R.plurals.wear_timers_running, count, count) else context.getString(R.string.wear_timer)
        val touch = WatchNotifications.openApp(context, Routes.TIMERS, REQUEST_TIMERS)
        val builder = NotificationCompat.Builder(context, WatchNotifications.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.wear_ic_notification)
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(touch)
        val status = if (next != null) {
            builder.setUsesChronometer(true).setChronometerCountDown(true).setWhen(next.endAt!!).setShowWhen(true)
            builder.setContentText(context.getString(R.string.wear_timer_ends_at, text.clock(next.endAt, state.use24h).full))
            val elapsedEnd = SystemClock.elapsedRealtime() + (next.endAt - now)
            Status.Builder().addTemplate("#timer#").addPart("timer", Status.TimerPart(elapsedEnd)).build()
        } else {
            val first = paused.first()
            val left = text.durationWords(first.remainingMillis)
            builder.setContentText(context.getString(R.string.wear_timer_paused_left, left))
            Status.Builder().addTemplate(context.getString(R.string.wear_timer_paused)).build()
        }
        OngoingActivity.Builder(context, WatchNotifications.ID_TIMERS, builder)
            .setStaticIcon(R.drawable.wear_ic_timer)
            .setTouchIntent(touch)
            .setStatus(status)
            .setTitle(title)
            .build()
            .apply(context)
        notify(WatchNotifications.ID_TIMERS, builder)
    }

    private fun stopwatch(context: Context, state: WatchState) {
        val stopwatch = state.stopwatch
        if (!stopwatch.running) {
            manager.cancel(WatchNotifications.ID_STOPWATCH)
            return
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val elapsed = StopwatchLogic.elapsed(stopwatch, StopwatchNow(nowElapsed, nowWall, stopwatch.startedBoot))
        val touch = WatchNotifications.openApp(context, Routes.STOPWATCH, REQUEST_STOPWATCH)
        val title = context.getString(R.string.wear_stopwatch)
        val builder = NotificationCompat.Builder(context, WatchNotifications.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.wear_ic_notification)
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setUsesChronometer(true)
            .setWhen(nowWall - elapsed)
            .setShowWhen(true)
            .setContentIntent(touch)
        OngoingActivity.Builder(context, WatchNotifications.ID_STOPWATCH, builder)
            .setStaticIcon(R.drawable.wear_ic_stopwatch)
            .setTouchIntent(touch)
            .setStatus(Status.Builder().addTemplate("#time#").addPart("time", Status.StopwatchPart(nowElapsed - elapsed)).build())
            .setTitle(title)
            .build()
            .apply(context)
        notify(WatchNotifications.ID_STOPWATCH, builder)
    }

    private fun snoozed(context: Context, text: WatchText, state: WatchState) {
        val snoozed = state.rings.active.filter { it.phase == RingPhase.SNOOZED && it.snoozedUntil != null }.minByOrNull { it.snoozedUntil!! }
        if (snoozed == null || state.rings.anyRinging) {
            manager.cancel(WatchNotifications.ID_SNOOZED)
            return
        }
        val until = text.clock(snoozed.snoozedUntil!!, state.use24h).full
        val builder = NotificationCompat.Builder(context, WatchNotifications.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.wear_ic_notification)
            .setContentTitle(text.ringTitle(snoozed))
            .setContentText(context.getString(R.string.wear_ring_snoozed_until, until))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(WatchNotifications.openApp(context, null, REQUEST_SNOOZED))
        // Missions cannot be skipped from a notification: a ring with missions is ended on its ring
        // screen when it rings again (or on the phone).
        if (RingRules.missions(snoozed).isEmpty()) {
            builder.addAction(R.drawable.wear_ic_alarm_off, context.getString(R.string.wear_action_dismiss), RingActionReceiver.pendingIntent(context, RingActionReceiver.ACTION_DISMISS, snoozed.seq))
        }
        notify(WatchNotifications.ID_SNOOZED, builder)
    }

    private fun nap(context: Context, text: WatchText, state: WatchState) {
        // The watch's own nap; the backup of a phone's nap is the phone's to show (and cancel).
        val nap = state.nap?.takeIf { !it.phoneNap }
        if (nap == null || nap.until <= System.currentTimeMillis()) {
            manager.cancel(WatchNotifications.ID_NAP)
            return
        }
        val until = text.clock(nap.until, state.use24h).full
        val builder = NotificationCompat.Builder(context, WatchNotifications.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.wear_ic_notification)
            .setContentTitle(context.getString(R.string.wear_nap_until, until))
            .setContentText(context.getString(R.string.wear_nap_on_watch_detail))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(nap.until)
            .setContentIntent(WatchNotifications.openApp(context, Routes.NAP, REQUEST_NAP))
            .addAction(R.drawable.wear_ic_alarm_off, context.getString(R.string.wear_nap_cancel), RingActionReceiver.pendingIntent(context, RingActionReceiver.ACTION_CANCEL_NAP, 0L))
        notify(WatchNotifications.ID_NAP, builder)
    }

    private fun canPost(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @android.annotation.SuppressLint("MissingPermission")
    private fun notify(id: Int, builder: NotificationCompat.Builder) {
        if (canPost()) manager.notify(id, builder.build())
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notify(tag: String, id: Int, builder: NotificationCompat.Builder) {
        if (canPost()) manager.notify(tag, id, builder.build())
    }

    private companion object {
        const val REQUEST_TIMERS = 41
        const val REQUEST_STOPWATCH = 42
        const val REQUEST_SNOOZED = 43
        const val REQUEST_NAP = 44
        const val REQUEST_PHONE_TIMERS = 45
    }
}
