package io.github.tweeter042.alarmclock.feature.clock.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationCompat
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.clock.R
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchMath
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerTransitions
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** Channels, tags and ids of the clock notifications. */
object ClockChannels {
    /** Running and paused timers (silent). */
    const val TIMERS = "clock_timers"

    /** The running or paused stopwatch (silent). */
    const val STOPWATCH = "clock_stopwatch"

    const val TAG_TIMER = "clock_timer"
    const val TAG_STOPWATCH = "clock_stopwatch"
    const val STOPWATCH_ID = 1

    /** Notification id of a timer (its tag keeps it apart from every other notification). */
    fun timerNotificationId(timerId: Long): Int = (timerId xor (timerId ushr 32)).toInt()

    /**
     * Creates (or refreshes the names of) both channels. Low importance: no sound, no heads-up,
     * shown in the shade, on the lock screen and as One UI live notifications.
     */
    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.createNotificationChannels(
                listOf(
                    channel(TIMERS, context.getString(R.string.clock_channel_timers_name), context.getString(R.string.clock_channel_timers_desc)),
                    channel(STOPWATCH, context.getString(R.string.clock_channel_stopwatch_name), context.getString(R.string.clock_channel_stopwatch_desc)),
                ),
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Clock channels could not be created", t)
        }
    }

    private fun channel(id: String, name: String, description: String) =
        NotificationChannel(id, name, NotificationManager.IMPORTANCE_LOW).apply {
            this.description = description
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

    internal const val TAG = "AlarmClock/ClockNotif"
}

/**
 * Builds the timer and stopwatch notifications. Running ones are ongoing, count down (timers) or
 * up (stopwatch) with the system chronometer, so they keep ticking without the app, and ask to
 * be promoted to an Android 16 Live Update (One UI Now Bar). A running timer's notification
 * removes itself when the timer ends: the engine's ring notification takes over.
 */
class ClockNotificationFactory(
    private val context: Context,
    private val formatters: UiFormatters,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    /** The notification for [timer] at [now], or null when it should not show one (idle, ringing, ended). */
    fun timer(timer: TimerModel, now: Long): Notification? {
        val endAt = timer.endAt
        val running = timer.state == TimerState.RUNNING && endAt != null && endAt > now
        val paused = timer.state == TimerState.PAUSED
        if (!running && !paused) return null
        val builder = base(ClockChannels.TIMERS, timerTitle(timer), contentIntent(MainIntents.ROUTE_TIMER, REQUEST_OPEN_TIMERS))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setSortKey(timer.createdAt.toString().padStart(SORT_KEY_LENGTH, '0'))
        if (running) {
            builder
                .setContentText(context.getString(R.string.clock_notif_timer_ends, formatters.time.time(endAt, zone)))
                .setOngoing(true)
                .setWhen(endAt)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setTimeoutAfter(endAt - now)
                .setRequestPromotedOngoing(true)
                .addAction(action(R.string.clock_action_pause, TimerActionReceiver.ACTION_PAUSE, timer.id))
                .addAction(action(R.string.clock_action_add_minute, TimerActionReceiver.ACTION_ADD_MINUTE, timer.id))
                .addAction(action(R.string.clock_action_stop, TimerActionReceiver.ACTION_STOP, timer.id))
        } else {
            val left = formatters.duration.countdown(TimerTransitions.remaining(timer, now))
            builder
                .setContentText(context.getString(R.string.clock_notif_timer_paused, left))
                .setOngoing(false)
                .setShowWhen(false)
                .addAction(action(R.string.clock_action_resume, TimerActionReceiver.ACTION_RESUME, timer.id))
                .addAction(action(R.string.clock_action_stop, TimerActionReceiver.ACTION_STOP, timer.id))
        }
        return builder.build()
    }

    /** The stopwatch notification at [now], or null after a reset. */
    fun stopwatch(state: StopwatchState, now: Long): Notification? {
        if (StopwatchMath.isReset(state)) return null
        val elapsed = StopwatchMath.elapsed(state, now)
        val builder = base(
            ClockChannels.STOPWATCH,
            context.getString(R.string.clock_notif_stopwatch_title),
            contentIntent(MainIntents.ROUTE_STOPWATCH, REQUEST_OPEN_STOPWATCH),
        ).setCategory(NotificationCompat.CATEGORY_STOPWATCH)
        if (state.running) {
            val text = if (state.laps.isEmpty()) {
                context.getString(R.string.clock_notif_stopwatch_running)
            } else {
                formatters.time.localize(context.resources.getQuantityString(R.plurals.clock_notif_stopwatch_laps, state.laps.size, state.laps.size))
            }
            builder
                .setContentText(text)
                .setOngoing(true)
                .setWhen(now - elapsed)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setRequestPromotedOngoing(true)
                .addAction(stopwatchAction(R.string.clock_action_pause, StopwatchActionReceiver.ACTION_PAUSE))
                .addAction(stopwatchAction(R.string.clock_action_lap, StopwatchActionReceiver.ACTION_LAP))
        } else {
            builder
                .setContentText(context.getString(R.string.clock_notif_stopwatch_paused, formatters.time.localize(StopwatchMath.format(elapsed))))
                .setOngoing(false)
                .setShowWhen(false)
                .addAction(stopwatchAction(R.string.clock_action_resume, StopwatchActionReceiver.ACTION_RESUME))
                .addAction(stopwatchAction(R.string.clock_action_reset, StopwatchActionReceiver.ACTION_RESET))
        }
        return builder.build()
    }

    /** The timer's label, or "5 min timer". */
    fun timerTitle(timer: TimerModel): String =
        timer.label.ifBlank { context.getString(R.string.clock_timer_default_label, formatters.duration.durationWithSeconds(timer.durationMs)) }

    private fun base(channel: String, title: String, content: PendingIntent) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(DsR.drawable.ds_ic_notification)
        .setContentTitle(title)
        .setContentIntent(content)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setLocalOnly(true)

    private fun contentIntent(route: String, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        MainIntents.openRoute(context, route),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(titleRes: Int, action: String, timerId: Long): NotificationCompat.Action {
        val intent = TimerActionReceiver.intent(context, action, timerId)
        val pending = PendingIntent.getBroadcast(context, TimerActionReceiver.requestCode(action), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // "+1 min" in the user's numerals.
        return NotificationCompat.Action.Builder(0, formatters.time.localize(context.getString(titleRes)), pending).build()
    }

    private fun stopwatchAction(titleRes: Int, action: String): NotificationCompat.Action {
        val intent = StopwatchActionReceiver.intent(context, action)
        val pending = PendingIntent.getBroadcast(context, StopwatchActionReceiver.requestCode(action), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Action.Builder(0, context.getString(titleRes), pending).build()
    }

    private companion object {
        /** Outside the engine's request-code blocks (1–31 in the top bits). */
        const val REQUEST_OPEN_TIMERS = 0x0043_4B01
        const val REQUEST_OPEN_STOPWATCH = 0x0043_4B02
        const val SORT_KEY_LENGTH = 20
    }
}
