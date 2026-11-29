package io.github.tweeter042.alarmclock.feature.sleep

import android.content.Context
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngine
import io.github.tweeter042.alarmclock.core.model.engine.AlarmEngineHooks
import io.github.tweeter042.alarmclock.core.model.repository.EventLogRepository
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.service.SmartHomeController
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.AndroidBedtimeAlarmScheduler
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.BedtimeController
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.PrefsBedtimeStateStore
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.SleepChannels
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.SystemBatteryReader
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.SystemBedtimeNotifier
import io.github.tweeter042.alarmclock.feature.sleep.bedtime.SystemDndControl
import io.github.tweeter042.alarmclock.feature.sleep.calculator.FallAsleepMigration
import io.github.tweeter042.alarmclock.feature.sleep.calculator.PrefsLegacyFallAsleepStore
import io.github.tweeter042.alarmclock.feature.sleep.internal.SleepTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What :feature:sleep needs from the rest of the app.
 *
 * @property smartHome SmartThings (feature:connected) for dimming the lights at bedtime, as a provider
 *   so it is only touched at bedtime (never while the graph is built, or before the first unlock
 *   just to register triggers); null = no lights.
 * @property engine the alarm engine (next alarm for the reminder text and the sleep log). It is
 *   created after these services (it takes their [SleepServices.hooks]), so it is a provider that
 *   may return null while not ready.
 */
class SleepDependencies(
    val settings: SettingsRepository,
    val events: EventLogRepository,
    val smartHome: () -> SmartHomeController?,
    val engine: () -> AlarmEngine?,
)

/**
 * Bedtime (reminder, Do Not Disturb, lights, battery check, sleep log) and its engine hooks,
 * built once by the app:
 *
 * ```
 * val sleep = SleepServices(app, SleepDependencies(data.settings, data.events, { connected.smartHome }) { engineRef.get() }, appScope)
 * // Engine:      hooks += sleep.hooks   (turns our Do Not Disturb off when the morning alarm is dismissed)
 * // onCreate():  sleep.start()          (Direct Boot safe; keeps the bedtime triggers in line with the settings)
 * ```
 *
 * Construction does no I/O and is safe in Direct Boot. Nothing here is needed for an alarm to
 * ring; every hook is guarded. The module's receivers and its sleep sound service do not need
 * this object: they reach the app graph themselves.
 */
class SleepServices(
    context: Context,
    private val deps: SleepDependencies,
    private val appScope: CoroutineScope,
) {
    private val appContext: Context = context.applicationContext ?: context
    private val started = AtomicBoolean(false)

    internal val bedtime: BedtimeController by lazy {
        BedtimeController(
            settings = deps.settings,
            events = deps.events,
            smartHome = deps.smartHome,
            nextAlarm = {
                deps.engine()?.nextAlarm?.let { flow ->
                    flow.value ?: withTimeoutOrNull(NEXT_ALARM_WAIT_MILLIS) { flow.filterNotNull().first() }
                }
            },
            scheduler = AndroidBedtimeAlarmScheduler(appContext),
            notifier = SystemBedtimeNotifier(appContext),
            dnd = SystemDndControl(appContext),
            battery = SystemBatteryReader(appContext),
            state = PrefsBedtimeStateStore(appContext),
        )
    }

    /** Add to the engine's hooks (CompositeEngineHooks): a dismissed morning alarm ends our Do Not Disturb. */
    val hooks: AlarmEngineHooks = object : AlarmEngineHooks {
        override suspend fun onRingFinished(ring: ActiveRing, outcome: RingOutcome) {
            try {
                bedtime.onRingFinished(ring.kind, outcome)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SleepTrace.e("Bedtime hook failed", e)
            }
        }
    }

    /**
     * Creates the notification channels and keeps the bedtime reminder and bedtime registered
     * with AlarmManager whenever the bedtime settings change (also right away). Idempotent; works
     * before the first unlock (settings live in device-protected storage).
     *
     * Also moves the wake-up calculator's old time-to-fall-asleep preference into the settings
     * once ([FallAsleepMigration]; after the first unlock, else `SleepBootReceiver` does it).
     */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        SleepChannels.ensure(appContext)
        appScope.launch {
            FallAsleepMigration(deps.settings, PrefsLegacyFallAsleepStore(appContext)).runSafely()
        }
        appScope.launch {
            deps.settings.settings
                .map { it.bedtime }
                .distinctUntilChanged()
                .catch { e -> if (e is CancellationException) throw e else SleepTrace.e("Settings unreadable; bedtime not scheduled", e) }
                .collect { bedtime ->
                    try {
                        this@SleepServices.bedtime.reschedule(bedtime)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        SleepTrace.e("Bedtime could not be scheduled", e)
                    }
                }
        }
    }

    private companion object {
        const val NEXT_ALARM_WAIT_MILLIS = 2_000L
    }
}
