package io.github.tweeter042.alarmclock.feature.sleep.bedtime

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.NextAlarm
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.entity.SleepLog
import io.github.tweeter042.alarmclock.core.model.entity.SleepSource
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.core.model.settings.AppSettings
import io.github.tweeter042.alarmclock.core.model.settings.BedtimeSettings
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.DAY_MILLIS
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeSchedule.MINUTE_MILLIS
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import kotlin.math.abs

/**
 * Everything bedtime does, independent of how it is triggered: keeps the reminder and bedtime
 * registered, shows the reminder, and at bedtime turns on Do Not Disturb, starts dimming the
 * lights slowly, checks the battery and records a [SleepLog]. In the morning it undoes our Do Not
 * Disturb.
 *
 * Every step is guarded: a failing step (SmartThings offline, no Do Not Disturb access, …) is
 * logged and never stops the others.
 */
class BedtimeController(
    private val settings: SettingsRepository,
    private val events: EventLogRepository,
    /** Read only when the lights are dimmed (SmartThings is not needed to register triggers). */
    private val smartHome: () -> SmartHomeController?,
    private val nextAlarm: suspend () -> NextAlarm?,
    private val scheduler: BedtimeAlarmScheduler,
    private val notifier: BedtimeNotifier,
    private val dnd: DndControl,
    private val battery: BatteryReader,
    private val state: BedtimeStateStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val mutex = Mutex()

    /** Registers the next reminder and bedtime for the current (or given) settings; cancels what is not needed. */
    suspend fun reschedule(bedtime: BedtimeSettings? = null) = mutex.withLock {
        val config = bedtime ?: readSettings()?.bedtime ?: return@withLock
        val now = clock()
        val upcoming = BedtimeSchedule.upcoming(config, now, zone())
        val reminder = upcoming.firstOrNull { it.kind == BedtimeTriggerKind.REMINDER }
        val bedtimeTrigger = upcoming.firstOrNull { it.kind == BedtimeTriggerKind.BEDTIME }
        if (reminder != null) scheduler.schedule(reminder) else scheduler.cancel(BedtimeTriggerKind.REMINDER)
        if (bedtimeTrigger != null) scheduler.schedule(bedtimeTrigger) else scheduler.cancel(BedtimeTriggerKind.BEDTIME)
        if (!config.enabled) notifier.cancelReminder()
        SleepTrace.i("Bedtime triggers: reminder=${reminder != null}, bedtime=${bedtimeTrigger != null}")
    }

    /** The reminder trigger fired for the bedtime at [bedtimeAt]. */
    suspend fun onReminder(bedtimeAt: Long) {
        val current = readSettings()
        try {
            val bedtime = current?.bedtime
            if (bedtime != null && isCurrent(bedtime, bedtimeAt)) {
                val minutes = ((bedtimeAt - clock()).coerceAtLeast(0) + MINUTE_MILLIS - 1) / MINUTE_MILLIS
                showReminder(current, bedtimeAt, minutes.toInt())
            } else {
                SleepTrace.i("Stale bedtime reminder ignored")
            }
        } finally {
            reschedule(current?.bedtime)
        }
    }

    /** Bedtime [bedtimeAt] has come: run the bedtime actions once, then register the next night. */
    suspend fun onBedtime(bedtimeAt: Long) {
        val current = readSettings()
        try {
            val bedtime = current?.bedtime
            when {
                bedtime == null || !isCurrent(bedtime, bedtimeAt) -> SleepTrace.i("Stale bedtime trigger ignored")
                state.lastBedtimeHandled == bedtimeAt -> SleepTrace.i("Bedtime already handled")
                else -> {
                    state.lastBedtimeHandled = bedtimeAt
                    runBedtime(current, bedtimeAt)
                }
            }
        } finally {
            reschedule(current?.bedtime)
        }
    }

    /** The safety net: the morning alarm did not switch our Do Not Disturb off in time. */
    suspend fun onDndRestoreDue() {
        restoreDnd(readSettings()?.bedtime?.disableDndAtAlarm ?: true, reason = "safety net")
    }

    /** From the engine hooks: a ring ended. A dismissed morning alarm ends the night. */
    suspend fun onRingFinished(kind: RingKind, outcome: RingOutcome) {
        if (!DndDecisions.endsTheNight(kind, outcome)) return
        if (state.ownedDndMode == null) return
        restoreDnd(readSettings()?.bedtime?.disableDndAtAlarm ?: true, reason = "alarm finished")
    }

    private suspend fun runBedtime(settings: AppSettings, bedtimeAt: Long) {
        val bedtime = settings.bedtime
        val next = step("next alarm") { withTimeoutOrNull(NEXT_ALARM_WAIT_MILLIS) { nextAlarm() } }
        val alarmAt = NightPlan.morningAlarmAt(bedtimeAt, next)
        if (BedtimeSchedule.reminderLeadMinutes(bedtime) == 0) step("reminder") { showReminder(settings, bedtimeAt, 0, next) }
        step("do not disturb") { enableDnd(bedtime, bedtimeAt, next) }
        step("battery") { checkBattery(settings, alarmAt) }
        step("sleep log") { recordSleepLog(bedtimeAt, NightPlan.expectedWake(bedtimeAt, next, bedtime.sleepGoalMinutes)) }
        step("lights") { dimLights(bedtime) }
    }

    private suspend fun showReminder(settings: AppSettings, bedtimeAt: Long, minutesBefore: Int, knownNext: NextAlarm? = null) {
        val next = knownNext ?: step("next alarm") { withTimeoutOrNull(NEXT_ALARM_WAIT_MILLIS) { nextAlarm() } }
        notifier.showReminder(
            ReminderContent(
                bedtimeAt = bedtimeAt,
                minutesBefore = minutesBefore,
                alarmAt = NightPlan.morningAlarmAt(bedtimeAt, next),
                goalMinutes = settings.bedtime.sleepGoalMinutes,
            ),
            settings.region,
        )
    }

    private fun enableDnd(bedtime: BedtimeSettings, bedtimeAt: Long, next: NextAlarm?) {
        val decision = DndDecisions.atBedtime(
            requested = bedtime.enableDnd,
            accessGranted = dnd.hasAccess(),
            current = dnd.current(),
            alarmsAllowedInPriority = dnd.alarmsAllowedInPriority(),
        )
        when (decision) {
            is BedtimeDndDecision.Enable -> if (dnd.set(decision.mode)) {
                state.ownedDndMode = decision.mode
                if (bedtime.disableDndAtAlarm) {
                    val at = NightPlan.dndRestoreAt(bedtimeAt, next, bedtime.sleepGoalMinutes)
                    scheduler.schedule(BedtimeTrigger(BedtimeTriggerKind.DND_RESTORE, at, bedtimeAt))
                }
                SleepTrace.i("Do Not Disturb on for the night (${decision.mode})")
            }
            BedtimeDndDecision.NoAccess -> SleepTrace.w("Do Not Disturb requested but access is not granted")
            BedtimeDndDecision.AlreadyActive -> SleepTrace.i("Do Not Disturb already active; left as it is")
            BedtimeDndDecision.NotRequested -> Unit
        }
    }

    private suspend fun restoreDnd(restoreRequested: Boolean, reason: String) = mutex.withLock {
        val owned = state.ownedDndMode
        when (DndDecisions.atWake(restoreRequested, owned, dnd.current(), dnd.hasAccess())) {
            WakeDndDecision.RESTORE -> {
                if (dnd.set(InterruptionMode.ALL)) SleepTrace.i("Do Not Disturb off ($reason)")
                state.ownedDndMode = null
                scheduler.cancel(BedtimeTriggerKind.DND_RESTORE)
            }
            WakeDndDecision.FORGET -> {
                state.ownedDndMode = null
                scheduler.cancel(BedtimeTriggerKind.DND_RESTORE)
            }
            WakeDndDecision.NOTHING -> Unit
        }
    }

    private fun checkBattery(settings: AppSettings, alarmAt: Long?) {
        val status = battery.read()
        if (BatteryDecisions.shouldWarn(settings.bedtime.batteryCheck, status.levelPercent, status.charging, settings.reliability.lowBatteryPercent)) {
            notifier.showLowBattery(status.levelPercent ?: return, alarmAt, settings.region)
        }
    }

    private suspend fun recordSleepLog(bedtimeAt: Long, expectedWake: Long) {
        val existing = withTimeoutOrNull(READ_TIMEOUT_MILLIS) { events.observeSleepLogs(bedtimeAt - DAY_MILLIS, bedtimeAt + 2 * DAY_MILLIS).first() }.orEmpty()
        if (NightPlan.alreadyLogged(existing, bedtimeAt)) return
        events.insertSleepLog(SleepLog(bedtimeAt = bedtimeAt, wakeAt = expectedWake, source = SleepSource.APP))
    }

    /**
     * The chosen lights that are on dim slowly to [DIM_LEVEL_PERCENT] over [DIM_MINUTES] minutes
     * ([SmartHomeController.dimSlowly]: lights that are off stay off, a light set by hand meanwhile
     * is left alone). This only starts it; SmartThings reports a failure later with its own notice.
     */
    private suspend fun dimLights(bedtime: BedtimeSettings) {
        if (!bedtime.dimLights || bedtime.dimDeviceIds.isEmpty()) return
        val home = runCatching(smartHome).getOrNull() ?: return
        val result = withTimeoutOrNull(LIGHTS_TIMEOUT_MILLIS) { home.dimSlowly(bedtime.dimDeviceIds, DIM_LEVEL_PERCENT, DIM_MINUTES) }
        when {
            result == null -> SleepTrace.w("Starting to dim the lights timed out")
            result.isFailure -> SleepTrace.w("Dimming the lights failed", result.exceptionOrNull())
            else -> SleepTrace.i("Lights dimming slowly for bedtime")
        }
    }

    /** True if [bedtimeAt] is still one of the bedtimes of [bedtime] (the user may have changed it since). */
    private fun isCurrent(bedtime: BedtimeSettings, bedtimeAt: Long): Boolean =
        BedtimeSchedule.bedtimesAround(bedtime, bedtimeAt, zone()).any { abs(it - bedtimeAt) < MINUTE_MILLIS }

    private suspend fun readSettings(): AppSettings? = try {
        withTimeoutOrNull(READ_TIMEOUT_MILLIS) { settings.current() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SleepTrace.e("Settings unreadable", e)
        null
    }

    private suspend fun <T> step(name: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SleepTrace.e("Bedtime step failed: $name", e)
        null
    }

    companion object {
        /** SmartThings lights that are on go down to this level at bedtime… */
        const val DIM_LEVEL_PERCENT = 10

        /** …slowly, over this many minutes. */
        const val DIM_MINUTES = 5

        private const val NEXT_ALARM_WAIT_MILLIS = 2_000L
        private const val READ_TIMEOUT_MILLIS = 4_000L
        private const val LIGHTS_TIMEOUT_MILLIS = 8_000L

        /** A controller wired to the app graph and the real system services (receivers, hooks). */
        fun create(context: Context, engine: () -> AlarmEngine? = { runCatching { context.appGraph().engine }.getOrNull() }): BedtimeController {
            val app = context.applicationContext ?: context
            val graph = app.appGraph()
            return BedtimeController(
                settings = graph.settings,
                events = graph.events,
                smartHome = { graph.smartHome },
                nextAlarm = { engine()?.nextAlarm?.let { flow -> flow.value ?: withTimeoutOrNull(NEXT_ALARM_WAIT_MILLIS) { flow.filterNotNull().first() } } },
                scheduler = AndroidBedtimeAlarmScheduler(app),
                notifier = SystemBedtimeNotifier(app),
                dnd = SystemDndControl(app),
                battery = SystemBatteryReader(app),
                state = PrefsBedtimeStateStore(app),
            )
        }
    }
}
