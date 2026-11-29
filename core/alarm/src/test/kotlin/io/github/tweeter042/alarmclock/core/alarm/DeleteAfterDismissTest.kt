package io.github.tweeter042.alarmclock.core.alarm

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.alarm.testing.EngineTestRule
import io.github.tweeter042.alarmclock.core.alarm.testing.TestEngineApp
import io.github.tweeter042.alarmclock.core.alarm.testing.eventually
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.alarm.AutoAction
import io.github.tweeter042.alarmclock.core.model.alarm.DismissConfig
import io.github.tweeter042.alarmclock.core.model.alarm.RepeatRule
import io.github.tweeter042.alarmclock.core.model.alarm.RingKind
import io.github.tweeter042.alarmclock.core.model.alarm.RingOutcome
import io.github.tweeter042.alarmclock.core.model.alarm.RingState
import io.github.tweeter042.alarmclock.core.model.entity.ScheduledTrigger
import io.github.tweeter042.alarmclock.core.model.entity.TriggerKind
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.core.model.time.IsoDays
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Alarm.deleteAfterDismiss: one-shot alarms (ACTION_SET_ALARM + EXTRA_SKIP_UI) delete themselves after use. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = TestEngineApp::class)
class DeleteAfterDismissTest {

    @get:Rule
    val rule = EngineTestRule()

    private val app get() = rule.app
    private val clock get() = app.clock

    private fun oneShot(h: Int = 9, m: Int = 0, dismiss: DismissConfig = DismissConfig()) =
        save(Alarm(time = AlarmTime(h, m), repeat = RepeatRule.Once(), label = "Pasta", dismiss = dismiss, deleteAfterDismiss = true))

    private fun save(alarm: Alarm): Alarm = runBlocking { app.data.alarms.getAlarm(app.data.alarms.upsert(alarm))!! }

    private fun stored(id: Long): Alarm? = runBlocking { app.data.alarms.getAlarm(id) }

    private fun ledger() = runBlocking { app.data.scheduleLedger.all() }

    private fun events() = runBlocking { app.data.events.between(0, Long.MAX_VALUE) }

    private fun DefaultAlarmEngine.ringing(alarm: Alarm): String {
        runBlocking { triggerNow(RingKind.ALARM, alarm.id, alarm) }
        return activeRing.value!!.ringId
    }

    @Test fun aOneShotAlarmIsDeletedOnceDismissedButNeverWhileSnoozed() {
        val alarm = oneShot()
        val engine = rule.startEngine()
        val ringId = engine.ringing(alarm)

        assertTrue(runBlocking { engine.snooze(ringId) })
        assertEquals(RingState.SNOOZED, engine.ring(ringId)?.state)
        assertEquals("kept, and on, while snoozed", true, stored(alarm.id)?.enabled)

        runBlocking { engine.dismiss(ringId) }
        assertNull("deleted after use", stored(alarm.id))
        eventually { assertTrue(ledger().none { it.sourceId == alarm.id && it.kind == TriggerKind.RING }) }
        assertEquals("the history stays", RingOutcome.DISMISSED, events().single().outcome)
    }

    @Test fun repeatingAlarmsAndOrdinaryOneTimeAlarmsAreNeverDeleted() {
        val repeating = save(
            Alarm(time = AlarmTime(9, 0), repeat = RepeatRule.Weekly(IsoDays.WEEKDAYS), label = "Daily", deleteAfterDismiss = true),
        )
        val ordinary = save(Alarm(time = AlarmTime(9, 5), repeat = RepeatRule.Once(), label = "Once"))
        val engine = rule.startEngine()

        runBlocking { engine.dismiss(engine.ringing(repeating)) }
        assertEquals("a repeating alarm stays on", true, stored(repeating.id)?.enabled)
        eventually { assertEquals(clock.at(2026, 11, 30, 9, 0), ledger().single { it.kind == TriggerKind.RING && it.sourceId == repeating.id }.triggerAt) }

        runBlocking { engine.dismiss(engine.ringing(ordinary)) }
        assertEquals("an ordinary one-time alarm is only switched off", false, stored(ordinary.id)?.enabled)
    }

    @Test fun dismissedOnTheWatchOrStoppedAutomaticallyAlsoCounts() {
        val watch = oneShot(9, 0)
        val auto = oneShot(9, 10, dismiss = DismissConfig(ringDurationMinutes = 1, autoAction = AutoAction.DISMISS))
        val engine = rule.startEngine()

        runBlocking { engine.dismiss(engine.ringing(watch), RingOutcome.DISMISSED_ON_WATCH) }
        assertNull(stored(watch.id))

        engine.ringing(auto)
        clock.now += 61_000
        eventually { assertNull(stored(auto.id)) }
        eventually { assertEquals(RingOutcome.AUTO_DISMISSED, events().single { it.sourceId == auto.id }.outcome) }
    }

    @Test fun aMissedOneShotAlarmIsDeleted() {
        val missed = oneShot(7, 0) // the clock says 08:00: missed by an hour (beyond the grace period)
        runBlocking {
            app.data.scheduleLedger.replaceAll(
                listOf(ScheduledTrigger(101, TriggerKind.RING, missed.id, clock.at(2026, 11, 27, 7, 0), clock.at(2026, 11, 27, 7, 0))),
            )
        }
        rule.markInstalled() // this phone's own ledger (the phone was off)
        rule.startEngine()
        assertNull(stored(missed.id))
        assertEquals(RingOutcome.MISSED, events().single().outcome)
    }

    @Test fun aOneShotAlarmDismissedInAdvanceIsDeleted() {
        val alarm = oneShot(9, 30)
        val engine = rule.startEngine()
        runBlocking { engine.dismissUpcoming(alarm.id) }
        assertNull(stored(alarm.id))
        assertEquals(RingOutcome.DISMISSED_IN_ADVANCE, events().single().outcome)
    }

    @Test fun switchingItOffWhileSnoozedKeepsIt() {
        val alarm = oneShot()
        val engine = rule.startEngine()
        val ringId = engine.ringing(alarm)
        runBlocking { engine.snooze(ringId) }
        // The user switches the alarm off: the snoozed ring is cancelled, the alarm is the user's to keep.
        runBlocking { app.data.alarms.setEnabled(alarm.id, false) }
        eventually { assertNull(engine.ring(ringId)) }
        assertNotNull(stored(alarm.id))
        eventually { assertEquals(RingOutcome.CANCELLED, events().single().outcome) }
    }

    @Test fun anAlarmEditedToKeepItselfIsOnlySwitchedOff() {
        // Edited back into an ordinary alarm while ringing (the stored alarm decides).
        val alarm = oneShot()
        val engine = rule.startEngine()
        val ringId = engine.ringing(alarm)
        runBlocking { app.data.alarms.update(alarm.id) { it.copy(deleteAfterDismiss = false) } }
        runBlocking { engine.dismiss(ringId) }
        assertEquals(false, stored(alarm.id)?.enabled)
    }
}
