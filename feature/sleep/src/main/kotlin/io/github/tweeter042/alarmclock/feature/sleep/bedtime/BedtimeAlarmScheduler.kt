package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace

/** Registers bedtime triggers with the system (faked in tests). */
interface BedtimeAlarmScheduler {
    fun schedule(trigger: BedtimeTrigger)
    fun cancel(kind: BedtimeTriggerKind)
}

/**
 * [BedtimeAlarmScheduler] on AlarmManager: `setExactAndAllowWhileIdle` (fires in Doze, does not
 * show in the status bar like the real alarms do), inexact while-idle if exact alarms are not
 * allowed. One PendingIntent per [BedtimeTriggerKind], so re-scheduling replaces the old one.
 */
class AndroidBedtimeAlarmScheduler(context: Context) : BedtimeAlarmScheduler {
    private val context: Context = context.applicationContext ?: context
    private val alarmManager: AlarmManager? = this.context.getSystemService(AlarmManager::class.java)

    // USE_EXACT_ALARM (declared; granted to this sideloaded alarm clock) covers exact alarms, and
    // canScheduleExactAlarms() is checked first: without it, or on a SecurityException, the
    // trigger falls back to an inexact while-idle alarm.
    @SuppressLint("MissingPermission")
    override fun schedule(trigger: BedtimeTrigger) {
        val manager = alarmManager ?: return
        val operation = pendingIntent(context, trigger.kind, trigger.bedtimeAt, create = true) ?: return
        try {
            if (manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.triggerAt, operation)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.triggerAt, operation)
            }
        } catch (e: SecurityException) {
            SleepTrace.w("Exact bedtime trigger refused; using an inexact one", e)
            runCatching { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.triggerAt, operation) }
        } catch (e: RuntimeException) {
            SleepTrace.e("Bedtime trigger could not be registered", e)
        }
    }

    override fun cancel(kind: BedtimeTriggerKind) {
        val operation = pendingIntent(context, kind, 0L, create = false) ?: return
        runCatching {
            alarmManager?.cancel(operation)
            operation.cancel()
        }
    }

    companion object {
        internal const val EXTRA_BEDTIME_AT = "io.github.tweeter042.alarmclock.sleep.extra.BEDTIME_AT"

        internal fun action(kind: BedtimeTriggerKind): String = "io.github.tweeter042.alarmclock.sleep.action.${kind.name}"

        internal fun kindOf(action: String?): BedtimeTriggerKind? =
            BedtimeTriggerKind.entries.firstOrNull { action(it) == action }

        internal fun requestCode(kind: BedtimeTriggerKind): Int = 0x51EE_0200 + kind.ordinal

        internal fun intent(context: Context, kind: BedtimeTriggerKind, bedtimeAt: Long): Intent =
            Intent(context, BedtimeReceiver::class.java)
                .setAction(action(kind))
                .putExtra(EXTRA_BEDTIME_AT, bedtimeAt)

        internal fun pendingIntent(context: Context, kind: BedtimeTriggerKind, bedtimeAt: Long, create: Boolean): PendingIntent? {
            val flags = PendingIntent.FLAG_IMMUTABLE or if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
            return PendingIntent.getBroadcast(context, requestCode(kind), intent(context, kind, bedtimeAt), flags)
        }
    }
}
