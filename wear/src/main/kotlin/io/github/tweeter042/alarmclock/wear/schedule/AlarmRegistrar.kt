package io.github.tweeter042.alarmclock.wear.schedule

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import io.github.tweeter042.alarmclock.wear.WatchLog
import io.github.tweeter042.alarmclock.wear.ui.WearMainActivity

/** AlarmManager registrations of the watch (faked in tests). */
interface AlarmRegistrar {
    /** Registers [triggers] and cancels [previous] registrations that are no longer planned. */
    fun apply(triggers: List<WatchTrigger>, previous: List<WatchTrigger>)

    /** Wakes the app in [delayMillis] through an exact alarm (lets it start a foreground service). */
    fun kick(delayMillis: Long)
}

/**
 * [AlarmRegistrar] on AlarmManager: rings use `setAlarmClock` (exact even in Doze; the system shows
 * the next one as "next alarm"), smart-wake windows `setExactAndAllowWhileIdle`. Permission
 * USE_EXACT_ALARM is granted at install for an alarm app.
 */
class AndroidAlarmRegistrar(context: Context, private val clock: () -> Long = System::currentTimeMillis) : AlarmRegistrar {
    private val appContext = context.applicationContext ?: context
    private val alarmManager: AlarmManager? = appContext.getSystemService(AlarmManager::class.java)

    override fun apply(triggers: List<WatchTrigger>, previous: List<WatchTrigger>) {
        val manager = alarmManager ?: return
        val planned = triggers.map { it.identity }.toSet()
        previous.filter { it.identity !in planned }.forEach { stale ->
            runCatching { manager.cancel(operation(stale.type, stale.id, stale.occurrenceAt, PendingIntent.FLAG_UPDATE_CURRENT)) }
                .onFailure { WatchLog.schedule.w("Could not cancel ${stale.identity}", it) }
        }
        triggers.forEach { register(manager, it) }
    }

    override fun kick(delayMillis: Long) {
        val manager = alarmManager ?: return
        register(manager, WatchTrigger(TriggerType.SMART_WAKE, KICK_ID, clock() + delayMillis.coerceAtLeast(0L)), kick = true)
    }

    // USE_EXACT_ALARM (declared) grants exact alarms to an alarm app; canScheduleExactAlarms() checks it.
    @SuppressLint("MissingPermission")
    private fun register(manager: AlarmManager, trigger: WatchTrigger, kick: Boolean = false) {
        val operation = operation(trigger.type, trigger.id, trigger.occurrenceAt, PendingIntent.FLAG_UPDATE_CURRENT, kick)
        try {
            if (!manager.canScheduleExactAlarms()) throw SecurityException("Exact alarms not allowed")
            if (trigger.isRing || kick) {
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(trigger.at, showIntent()), operation)
            } else {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.at, operation)
            }
        } catch (e: SecurityException) {
            // Exact alarms refused (should not happen with USE_EXACT_ALARM): still wake as close as allowed.
            WatchLog.schedule.e("Exact alarm refused for ${trigger.identity}", e)
            runCatching { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.at, operation) }
        }
    }

    private fun operation(type: TriggerType, id: Long, occurrenceAt: Long, flags: Int, kick: Boolean = false): PendingIntent {
        val intent = Intent(appContext, WatchAlarmReceiver::class.java)
            .setAction(WatchAlarmReceiver.ACTION_TRIGGER)
            // The data makes every registration a distinct PendingIntent; extras carry the details.
            .setData("$URI_PREFIX${if (kick) "kick" else type.name.lowercase()}/$id".toUri())
            .putExtra(WatchAlarmReceiver.EXTRA_TYPE, if (kick) WatchAlarmReceiver.TYPE_KICK else type.name)
            .putExtra(WatchAlarmReceiver.EXTRA_ID, id)
            .putExtra(WatchAlarmReceiver.EXTRA_OCCURRENCE, occurrenceAt)
        return PendingIntent.getBroadcast(appContext, requestCode(type, id, kick), intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun showIntent(): PendingIntent = PendingIntent.getActivity(
        appContext,
        SHOW_REQUEST_CODE,
        Intent(appContext, WearMainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val URI_PREFIX = "alarmclock-watch://trigger/"
        private const val SHOW_REQUEST_CODE = 7_000_000
        private const val KICK_ID = -1L

        /** Request codes: 1 000 000 per trigger type, the low bits of the id. */
        fun requestCode(type: TriggerType, id: Long, kick: Boolean = false): Int =
            if (kick) 9_000_000 else (type.ordinal + 1) * 1_000_000 + (id and 0xFFFFF).toInt()
    }
}
