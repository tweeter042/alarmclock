package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.sleep.calculator.FallAsleepMigration
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Fires the bedtime reminder, bedtime itself and the Do Not Disturb safety net. */
class BedtimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = AndroidBedtimeAlarmScheduler.kindOf(intent.action) ?: return
        val bedtimeAt = intent.getLongExtra(AndroidBedtimeAlarmScheduler.EXTRA_BEDTIME_AT, 0L)
        runAsync(context, "bedtime $kind") {
            val controller = BedtimeController.create(context)
            when (kind) {
                BedtimeTriggerKind.REMINDER -> controller.onReminder(bedtimeAt)
                BedtimeTriggerKind.BEDTIME -> controller.onBedtime(bedtimeAt)
                BedtimeTriggerKind.DND_RESTORE -> controller.onDndRestoreDue()
            }
        }
    }
}

/**
 * Re-registers the bedtime triggers after a reboot, an app update and clock or time-zone changes;
 * after the first unlock (BOOT_COMPLETED) it also finishes the move of the calculator's old
 * preference into the settings ([FallAsleepMigration]).
 */
class SleepBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        runAsync(context, "reschedule after ${intent.action?.substringAfterLast('.')}") {
            BedtimeController.create(context).reschedule()
            // The first unlock: the calculator's old preference (credential-encrypted) can be moved now.
            if (intent.action == Intent.ACTION_BOOT_COMPLETED) FallAsleepMigration.create(context).runSafely()
        }
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}

/**
 * Runs [block] on the app scope (off the main thread) while the broadcast is kept alive with
 * goAsync(), bounded so the receiver always finishes within the system's broadcast timeout.
 */
private fun BroadcastReceiver.runAsync(context: Context, what: String, block: suspend () -> Unit) {
    val pending = goAsync()
    val scope = runCatching { context.appGraph().appScope }.getOrElse { CoroutineScope(SupervisorJob()) }
    scope.launch(Dispatchers.IO) {
        try {
            if (withTimeoutOrNull(RECEIVER_BUDGET_MILLIS) { block() } == null) SleepTrace.w("Timed out: $what")
        } catch (e: CancellationException) {
            SleepTrace.w("Cancelled: $what")
        } catch (e: Exception) {
            SleepTrace.e("Failed: $what", e)
        } finally {
            runCatching { pending?.finish() }
        }
    }
}

/** Bedtime work (settings, Do Not Disturb, SmartThings with its own 8 s limit) must end before the 10 s broadcast limit. */
private const val RECEIVER_BUDGET_MILLIS = 9_500L
