package io.github.tweeter042.alarmclock.feature.clock.stopwatch

import io.github.tweeter042.alarmclock.core.model.entity.StopwatchState
import io.github.tweeter042.alarmclock.feature.clock.testing.FakeStopwatchRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StopwatchMathTest {
    private val t0 = 5_000_000L

    @Test
    fun startPauseResumeAccumulates() {
        var s = StopwatchMath.start(StopwatchState(), t0)
        assertTrue(s.running)
        assertEquals(1_500, StopwatchMath.elapsed(s, t0 + 1_500))
        s = StopwatchMath.pause(s, t0 + 2_000)
        assertFalse(s.running)
        assertNull(s.startedAt)
        assertEquals(2_000, StopwatchMath.elapsed(s, t0 + 99_000))
        s = StopwatchMath.start(s, t0 + 10_000)
        assertEquals(2_500, StopwatchMath.elapsed(s, t0 + 10_500))
        // Starting a running stopwatch again changes nothing.
        assertSame(s, StopwatchMath.start(s, t0 + 11_000))
        val idle = StopwatchState()
        assertSame(idle, StopwatchMath.pause(idle, t0))
    }

    @Test
    fun lapsAreTakenOnlyWhileRunning() {
        var s = StopwatchMath.start(StopwatchState(), t0)
        s = StopwatchMath.lap(s, t0 + 10_000)
        s = StopwatchMath.lap(s, t0 + 25_000)
        s = StopwatchMath.lap(s, t0 + 32_000)
        assertEquals(listOf(10_000L, 25_000L, 32_000L), s.laps)
        val paused = StopwatchMath.pause(s, t0 + 40_000)
        assertSame(paused, StopwatchMath.lap(paused, t0 + 41_000))
        val laps = StopwatchMath.laps(s)
        assertEquals(listOf(10_000L, 15_000L, 7_000L), laps.map { it.lapMs })
        assertEquals(listOf(1, 2, 3), laps.map { it.number })
        assertEquals(32_000L, laps.last().totalMs)
    }

    @Test
    fun currentLapRunsFromTheLastLap() {
        var s = StopwatchMath.start(StopwatchState(), t0)
        assertEquals(Lap(1, 4_000, 4_000), StopwatchMath.currentLap(s, t0 + 4_000))
        s = StopwatchMath.lap(s, t0 + 10_000)
        assertEquals(Lap(2, 2_500, 12_500), StopwatchMath.currentLap(s, t0 + 12_500))
    }

    @Test
    fun bestAndWorstLaps() {
        val laps = StopwatchMath.laps(StopwatchState(laps = listOf(10_000, 25_000, 32_000, 50_000)))
        // Lap times 10 s, 15 s, 7 s, 18 s.
        assertEquals(LapStats(best = 3, worst = 4), StopwatchMath.stats(laps))
        assertEquals(LapStats(null, null), StopwatchMath.stats(laps.take(1)))
        val equal = StopwatchMath.laps(StopwatchState(laps = listOf(5_000, 10_000)))
        assertEquals(LapStats(null, null), StopwatchMath.stats(equal))
    }

    @Test
    fun lapsAreCappedAndNeverGoBackInTime() {
        val full = StopwatchState(running = true, startedAt = t0, laps = List(StopwatchMath.MAX_LAPS) { it.toLong() })
        assertSame(full, StopwatchMath.lap(full, t0 + 1_000_000))
        // The clock was set back: no lap before the previous one, no negative time.
        val s = StopwatchState(running = true, startedAt = t0, laps = listOf(50_000))
        assertSame(s, StopwatchMath.lap(s, t0 + 10_000))
        assertEquals(0, StopwatchMath.elapsed(StopwatchState(running = true, startedAt = t0), t0 - 5_000))
    }

    @Test
    fun readingsAreMinutesSecondsAndHundredths() {
        assertEquals("00:00.00", StopwatchMath.format(0))
        assertEquals("00:05.23", StopwatchMath.format(5_239))
        assertEquals("01:23.45", StopwatchMath.format(83_450))
        assertEquals("59:59.99", StopwatchMath.format(3_599_999))
        assertEquals("1:00:00.00", StopwatchMath.format(3_600_000))
        assertEquals("12:34:56.78", StopwatchMath.format(45_296_780))
        assertEquals(StopwatchReading("01:23", "45"), StopwatchMath.reading(83_459))
    }

    @Test
    fun shareTextListsTheTotalAndEveryLap() {
        val s = StopwatchState(running = false, accumulatedMs = 40_000, laps = listOf(10_000, 25_000))
        val text = StopwatchMath.shareText(s, t0, header = { "Total $it" }, line = { n, lap, total -> "#$n $lap $total" })
        assertEquals("Total 00:40.00\n#1 00:10.00 00:10.00\n#2 00:15.00 00:25.00", text)
    }

    @Test
    fun resetClearsEverything() {
        assertTrue(StopwatchMath.isReset(StopwatchMath.reset(t0)))
        assertFalse(StopwatchMath.isReset(StopwatchState(accumulatedMs = 1)))
        assertFalse(StopwatchMath.isReset(StopwatchState(running = true, startedAt = t0)))
    }

    @Test
    fun controllerPersistsEveryChange() = runTest {
        val repo = FakeStopwatchRepository()
        var now = t0
        val controller = StopwatchController(repo) { now }
        controller.toggle()
        assertTrue(repo.current().running)
        now += 3_000
        controller.lap()
        now += 2_000
        controller.toggle()
        assertEquals(StopwatchState(running = false, startedAt = null, accumulatedMs = 5_000, laps = listOf(3_000), updatedAt = t0 + 5_000), repo.current())
        now += 1_000
        controller.reset()
        assertEquals(StopwatchState(updatedAt = t0 + 6_000), repo.current())
    }

    // --- shared with the watch: every change says when it happened ----------------------------------

    @Test
    fun everyChangeIsStampedAndNoChangeKeepsTheStamp() {
        var s = StopwatchMath.start(StopwatchState(), t0)
        assertEquals(t0, s.updatedAt)
        s = StopwatchMath.lap(s, t0 + 1_000)
        assertEquals(t0 + 1_000, s.updatedAt)
        s = StopwatchMath.pause(s, t0 + 2_000)
        assertEquals(t0 + 2_000, s.updatedAt)
        assertSame("a paused stopwatch takes no lap", s, StopwatchMath.lap(s, t0 + 3_000))
        assertSame(s, StopwatchMath.pause(s, t0 + 3_000))
        val running = StopwatchMath.start(s, t0 + 4_000)
        assertSame(running, StopwatchMath.start(running, t0 + 5_000))
        assertEquals(t0 + 6_000, StopwatchMath.reset(t0 + 6_000).updatedAt)
    }

    @Test
    fun theWatchStopwatchIsTakenOverOnlyWhenNewer() = runTest {
        val repo = FakeStopwatchRepository(StopwatchState(running = true, startedAt = t0, laps = listOf(1_000), updatedAt = t0 + 1_000))
        val shown = mutableListOf<StopwatchState>()
        val notifier = object : io.github.tweeter042.alarmclock.feature.clock.notification.StopwatchNotifier {
            override suspend fun show(state: StopwatchState) {
                shown += state
            }
        }
        val controller = StopwatchController(repo, notifier) { t0 + 9_000 }
        // Older than the phone's lap: kept as it is, no notification.
        assertFalse(controller.adopt(StopwatchState(running = false, accumulatedMs = 500, updatedAt = t0 + 500)))
        assertEquals(t0 + 1_000, repo.current().updatedAt)
        assertTrue(shown.isEmpty())
        // Paused on the watch later: the phone takes it over and its notification follows.
        val watch = StopwatchState(running = false, accumulatedMs = 4_000, laps = listOf(1_000), updatedAt = t0 + 4_000)
        assertTrue(controller.adopt(watch))
        assertEquals(watch, repo.current())
        assertEquals(listOf(watch), shown)
        assertFalse("the same copy again is not newer", controller.adopt(watch))
    }

    @Test
    fun aStopwatchNeverUsedSinceTheUpdateTakesOverTheWatchStopwatch() = runTest {
        // Stored before change times existed: at zero, time 0. The watch's was running then too.
        val repo = FakeStopwatchRepository(StopwatchState())
        val controller = StopwatchController(repo) { t0 }
        val watch = StopwatchState(running = true, startedAt = t0 - 5_000, updatedAt = 0L)
        assertTrue(controller.adopt(watch))
        assertEquals(watch, repo.current())
        // One in use is only replaced by a newer one.
        assertFalse(controller.adopt(StopwatchState(updatedAt = 0L)))
        assertEquals(watch, repo.current())
    }
}
