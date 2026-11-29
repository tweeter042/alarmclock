package io.github.tweeter042.alarmclock.feature.clock.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.tweeter042.alarmclock.core.model.AppGraph
import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchController
import io.github.tweeter042.alarmclock.feature.clock.timer.TimerController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Posts and removes clock notifications; never throws (missing permission, system errors). */
internal class NotificationPoster(context: Context, private val settings: SettingsRepository) {
    val context: Context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    /** A factory for the current language and the user's 12/24 h and numeral settings. */
    suspend fun factory(): ClockNotificationFactory {
        val region = try {
            withTimeoutOrNull(SETTINGS_TIMEOUT_MILLIS) { settings.current().region }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(ClockChannels.TAG, "Settings unavailable for a notification (${e.javaClass.simpleName})")
            null
        } ?: RegionSettings()
        return ClockNotificationFactory(context, UiFormatters.from(context, region))
    }

    fun post(tag: String, id: Int, notification: Notification) {
        if (!canPost()) return
        ClockChannels.ensure(context)
        try {
            manager.notify(tag, id, notification)
        } catch (e: SecurityException) {
            Log.w(ClockChannels.TAG, "Notification not allowed", e)
        } catch (t: Throwable) {
            Log.e(ClockChannels.TAG, "Notification failed", t)
        }
    }

    fun cancel(tag: String, id: Int) {
        try {
            manager.cancel(tag, id)
        } catch (t: Throwable) {
            Log.w(ClockChannels.TAG, "Notification could not be removed", t)
        }
    }

    /** Ids of the notifications with [tag] this app shows right now. */
    fun activeIds(tag: String): Set<Int> = try {
        context.getSystemService(NotificationManager::class.java)?.activeNotifications
            ?.filter { it.tag == tag }?.map { it.id }?.toSet().orEmpty()
    } catch (t: Throwable) {
        emptySet()
    }

    private fun canPost(): Boolean =
        manager.areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val SETTINGS_TIMEOUT_MILLIS = 1_500L
    }
}

/** [TimerNotifier] with system notifications (one per timer, tag [ClockChannels.TAG_TIMER]). */
internal class SystemTimerNotifier(
    private val poster: NotificationPoster,
    private val now: () -> Long = System::currentTimeMillis,
) : TimerNotifier {
    override suspend fun show(timer: TimerModel) {
        val notification = poster.factory().timer(timer, now())
        val id = ClockChannels.timerNotificationId(timer.id)
        if (notification == null) poster.cancel(ClockChannels.TAG_TIMER, id) else poster.post(ClockChannels.TAG_TIMER, id, notification)
    }

    override suspend fun cancel(timerId: Long) = poster.cancel(ClockChannels.TAG_TIMER, ClockChannels.timerNotificationId(timerId))
}

/** [StopwatchNotifier] with a system notification (tag [ClockChannels.TAG_STOPWATCH]). */
internal class SystemStopwatchNotifier(
    private val poster: NotificationPoster,
    private val now: () -> Long = System::currentTimeMillis,
) : StopwatchNotifier {
    override suspend fun show(state: StopwatchState) {
        val notification = poster.factory().stopwatch(state, now())
        if (notification == null) {
            poster.cancel(ClockChannels.TAG_STOPWATCH, ClockChannels.STOPWATCH_ID)
        } else {
            poster.post(ClockChannels.TAG_STOPWATCH, ClockChannels.STOPWATCH_ID, notification)
        }
    }
}

/** Controllers wired to the real notifications, for the screens and the notification buttons. */
internal object ClockControllers {
    fun timer(context: Context, graph: AppGraph, now: () -> Long = System::currentTimeMillis): TimerController =
        TimerController(graph.timers, graph.engine, SystemTimerNotifier(NotificationPoster(context, graph.settings), now), now)

    fun stopwatch(context: Context, graph: AppGraph, now: () -> Long = System::currentTimeMillis): StopwatchController =
        StopwatchController(graph.stopwatch, SystemStopwatchNotifier(NotificationPoster(context, graph.settings), now), now)
}
