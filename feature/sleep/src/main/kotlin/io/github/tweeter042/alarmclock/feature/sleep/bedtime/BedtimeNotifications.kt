package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.tweeter042.alarmclock.core.model.settings.RegionSettings
import io.github.tweeter042.alarmclock.core.ui.format.UiFormatters
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.sleep.R
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import io.github.tweeter042.alarmclock.feature.sleep.sounds.SleepSoundService
import java.time.ZoneId
import io.github.tweeter042.alarmclock.core.designsystem.R as DsR

/** Channels, tags and ids of this module's notifications. */
object SleepChannels {
    /** Bedtime reminder ("Bedtime in 30 min"). */
    const val BEDTIME = "sleep_bedtime"

    /** "Charge your phone" at bedtime. */
    const val BATTERY = "sleep_battery"

    /** The sleep sound player (silent, ongoing while playing). */
    const val SOUNDS = "sleep_sounds"

    internal const val TAG_REMINDER = "sleep_bedtime"
    internal const val TAG_BATTERY = "sleep_battery"
    internal const val ID_REMINDER = 0x51EE_0001
    internal const val ID_BATTERY = 0x51EE_0002

    /** Foreground notification of [SleepSoundService] (untagged: startForeground has no tag). */
    internal const val ID_SOUNDS = 0x51EE_0003

    /** Creates (or renames, after a language change) the three channels. Never throws. */
    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.createNotificationChannels(
                listOf(
                    NotificationChannel(BEDTIME, context.getString(R.string.sleep_channel_bedtime_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = context.getString(R.string.sleep_channel_bedtime_desc)
                        setShowBadge(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                    NotificationChannel(BATTERY, context.getString(R.string.sleep_channel_battery_name), NotificationManager.IMPORTANCE_HIGH).apply {
                        description = context.getString(R.string.sleep_channel_battery_desc)
                        setShowBadge(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                    NotificationChannel(SOUNDS, context.getString(R.string.sleep_channel_sounds_name), NotificationManager.IMPORTANCE_LOW).apply {
                        description = context.getString(R.string.sleep_channel_sounds_desc)
                        setSound(null, null)
                        enableVibration(false)
                        setShowBadge(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                ),
            )
        } catch (e: RuntimeException) {
            SleepTrace.e("Sleep notification channels could not be created", e)
        }
    }
}

/** What the bedtime reminder says. */
data class ReminderContent(
    val bedtimeAt: Long,
    /** Minutes until bedtime (0 = it is bedtime now). */
    val minutesBefore: Int,
    /** The morning alarm, if one rings during the night. */
    val alarmAt: Long?,
    val goalMinutes: Int,
)

/** Posts the bedtime notifications (faked in tests). */
interface BedtimeNotifier {
    fun showReminder(content: ReminderContent, region: RegionSettings)
    fun showLowBattery(levelPercent: Int, alarmAt: Long?, region: RegionSettings)
    fun cancelReminder()
}

/** [BedtimeNotifier] that posts real notifications on the [SleepChannels]. */
class SystemBedtimeNotifier(context: Context, private val zone: () -> ZoneId = ZoneId::systemDefault) : BedtimeNotifier {
    private val context: Context = context.applicationContext ?: context

    override fun showReminder(content: ReminderContent, region: RegionSettings) {
        post(SleepChannels.TAG_REMINDER, SleepChannels.ID_REMINDER, BedtimeNotificationFactory(context, UiFormatters.from(context, region), zone()).reminder(content))
    }

    override fun showLowBattery(levelPercent: Int, alarmAt: Long?, region: RegionSettings) {
        post(SleepChannels.TAG_BATTERY, SleepChannels.ID_BATTERY, BedtimeNotificationFactory(context, UiFormatters.from(context, region), zone()).lowBattery(levelPercent, alarmAt))
    }

    override fun cancelReminder() {
        runCatching { NotificationManagerCompat.from(context).cancel(SleepChannels.TAG_REMINDER, SleepChannels.ID_REMINDER) }
    }

    private fun post(tag: String, id: Int, notification: Notification) {
        SleepChannels.ensure(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            SleepTrace.i("Notifications are off; bedtime notice not shown")
            return
        }
        try {
            manager.notify(tag, id, notification)
        } catch (e: SecurityException) {
            SleepTrace.w("Bedtime notice not allowed", e)
        }
    }
}

/** Builds the reminder and battery notifications (separate from posting so it can be tested). */
class BedtimeNotificationFactory(
    private val context: Context,
    private val formatters: UiFormatters,
    private val zone: ZoneId,
) {
    fun reminder(content: ReminderContent): Notification {
        val title = if (content.minutesBefore <= 0) {
            context.getString(R.string.sleep_notif_reminder_title_now)
        } else {
            formatters.time.localize(context.resources.getQuantityString(R.plurals.sleep_notif_reminder_title, content.minutesBefore, content.minutesBefore))
        }
        val bedtime = formatters.time.time(content.bedtimeAt, zone)
        val text = when {
            content.alarmAt != null -> context.getString(
                R.string.sleep_notif_reminder_text_alarm,
                bedtime,
                formatters.duration.duration(content.alarmAt - content.bedtimeAt),
                formatters.time.time(content.alarmAt, zone),
            )
            content.minutesBefore <= 0 -> context.getString(R.string.sleep_notif_reminder_text_now)
            else -> context.getString(R.string.sleep_notif_reminder_text, bedtime)
        }
        return NotificationCompat.Builder(context, SleepChannels.BEDTIME)
            .setSmallIcon(DsR.drawable.ds_ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setWhen(content.bedtimeAt)
            .setShowWhen(true)
            .setTimeoutAfter(REMINDER_TIMEOUT_MILLIS + content.minutesBefore.coerceAtLeast(0) * 60_000L)
            .setContentIntent(activity(MainIntents.ROUTE_SLEEP, REQUEST_OPEN_SLEEP))
            .addAction(0, context.getString(R.string.sleep_notif_action_sounds), soundsIntent())
            .addAction(0, context.getString(R.string.sleep_notif_action_bedside), activity(MainIntents.ROUTE_BEDSIDE, REQUEST_OPEN_BEDSIDE))
            .build()
    }

    fun lowBattery(levelPercent: Int, alarmAt: Long?): Notification {
        val level = formatters.time.localize(context.getString(R.string.sleep_percent, levelPercent))
        val text = if (alarmAt != null) {
            context.getString(R.string.sleep_notif_battery_text_alarm, level, formatters.time.time(alarmAt, zone))
        } else {
            context.getString(R.string.sleep_notif_battery_text, level)
        }
        return NotificationCompat.Builder(context, SleepChannels.BATTERY)
            .setSmallIcon(DsR.drawable.ds_ic_notification)
            .setContentTitle(context.getString(R.string.sleep_notif_battery_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(BATTERY_TIMEOUT_MILLIS)
            .setContentIntent(activity(MainIntents.ROUTE_SLEEP, REQUEST_OPEN_SLEEP))
            .build()
    }

    private fun activity(route: String, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        MainIntents.openRoute(context, route),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun soundsIntent(): PendingIntent = PendingIntent.getForegroundService(
        context,
        REQUEST_START_SOUNDS,
        SleepSoundService.playLastIntent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val REQUEST_OPEN_SLEEP = 0x51EE_0101
        const val REQUEST_OPEN_BEDSIDE = 0x51EE_0102
        const val REQUEST_START_SOUNDS = 0x51EE_0103
        const val REMINDER_TIMEOUT_MILLIS = 2 * 60 * 60_000L
        const val BATTERY_TIMEOUT_MILLIS = 3 * 60 * 60_000L
    }
}
