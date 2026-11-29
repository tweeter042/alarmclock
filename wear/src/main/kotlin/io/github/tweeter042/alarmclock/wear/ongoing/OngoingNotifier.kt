package io.github.tweeter042.alarmclock.wear.ongoing

import android.Manifest
import android.app.PendingIntent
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
import io.github.tweeter042.alarmclock.wear.ui.Routes
import io.github.tweeter042.alarmclock.wear.ui.format.WatchText
import io.github.tweeter042.alarmclock.wear.ui.theme.WatchLocale

/**
 * Ongoing notifications (Wear Ongoing Activities, shown on the watch face) for running timers and
 * the stopwatch, plus plain notifications for snoozed rings and the watch's own nap, each with the
 * action that ends it. Re-posted only when what they show changes.
 */
class OngoingNotifier(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val manager = NotificationManagerCompat.from(appContext)

    @Volatile private var lastKey: Any? = null

    private data class Key(
        val timers: List<Any>,
        val stopwatch: Any,
        val snoozed: List<Pair<Long, Long?>>,
        val nap: Long?,
        val language: String,
        val use24h: Boolean,
    )

    fun refresh(state: WatchState) {
        val key = Key(
            timers = state.timers.map { Triple(it.id, it.status, it.endAt ?: it.remainingMillis) },
            stopwatch = Triple(state.stopwatch.running, state.stopwatch.startedAtWall, state.stopwatch.accumulatedMillis),
            snoozed = state.rings.active.filter { it.phase == RingPhase.SNOOZED }.map { it.seq to it.snoozedUntil },
            nap = state.nap?.until,
            language = state.language,
            use24h = state.use24h,
        )
        if (key == lastKey) return
        lastKey = key
        if (!canPost()) return
        val context = WatchLocale.localized(appContext, state.language)
        val text = WatchText(context)
        runCatching { timers(context, text, state) }.onFailure { WatchLog.clock.w("Timer notification failed", it) }
        runCatching { stopwatch(context, state) }.onFailure { WatchLog.clock.w("Stopwatch notification failed", it) }
        runCatching { snoozed(context, text, state) }.onFailure { WatchLog.ring.w("Snooze notification failed", it) }
        runCatching { nap(context, text, state) }.onFailure { WatchLog.ring.w("Nap notification failed", it) }
    }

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
            .addAction(R.drawable.wear_ic_alarm_off, context.getString(R.string.wear_action_dismiss), RingActionReceiver.pendingIntent(context, RingActionReceiver.ACTION_DISMISS, snoozed.seq))
        notify(WatchNotifications.ID_SNOOZED, builder)
    }

    private fun nap(context: Context, text: WatchText, state: WatchState) {
        val nap = state.nap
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

    private companion object {
        const val REQUEST_TIMERS = 41
        const val REQUEST_STOPWATCH = 42
        const val REQUEST_SNOOZED = 43
        const val REQUEST_NAP = 44
    }
}
