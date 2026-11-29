package io.github.tweeter042.alarmclock.feature.alarms.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.ZoneId
import java.time.ZonedDateTime

/** Runs `Dispatchers.Main` (viewModelScope) on a test dispatcher. */
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

/** The tests' clock: Saturday 28 November 2026, 23:36 in Bangkok. */
object TestTime {
    val ZONE: ZoneId = ZoneId.of("Asia/Bangkok")
    val NOW: ZonedDateTime = ZonedDateTime.of(2026, 11, 28, 23, 36, 0, 0, ZONE)
    val NOW_MILLIS: Long = NOW.toInstant().toEpochMilli()
}
