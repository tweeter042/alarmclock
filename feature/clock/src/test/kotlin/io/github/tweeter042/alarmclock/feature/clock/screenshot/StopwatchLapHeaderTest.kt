package io.github.tweeter042.alarmclock.feature.clock.screenshot

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.clock.ClockTestTags
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchActions
import io.github.tweeter042.alarmclock.feature.clock.stopwatch.StopwatchScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.TimeZone

/** The lap table's header describes the columns the rows below really have. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class StopwatchLapHeaderTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Samples.ZONE))
    }

    private fun showLaps() {
        compose.setContent {
            ScreenshotHost(Samples.settings(ThemeId.MINIMAL), dark = false) {
                StopwatchScreen(Samples.stopwatchRunning, StopwatchActions(), topActions = { SampleTopActions() })
            }
        }
        compose.waitForIdle()
    }

    private fun header(title: String): DpRect =
        compose.onNode(hasText(title) and hasAnyAncestor(hasTestTag(ClockTestTags.LAP_HEADER))).getUnclippedBoundsInRoot()

    @Test
    fun `three columns side by side at ordinary text sizes`() {
        showLaps()
        val lap = header("Lap")
        val lapTime = header("Lap time")
        val total = header("Total")
        assertEquals(lapTime.top.value, total.top.value, 0.5f)
        assertTrue("$lap / $lapTime", lap.right <= lapTime.left)
        assertTrue("$lapTime / $total", lapTime.right <= total.left)
    }

    @Test
    @Config(fontScale = 2.0f)
    fun `with very large text lap time sits above total, end-aligned, as in the rows`() {
        showLaps()
        val lapTime = header("Lap time")
        val total = header("Total")
        assertTrue("$lapTime / $total", lapTime.bottom <= total.top)
        assertEquals(lapTime.right.value, total.right.value, 0.5f)
        // No empty middle column: the titles end where the stacked values end, at the right edge.
        assertTrue("$lapTime / ${header("Lap")}", header("Lap").right <= minOf(lapTime.left, total.left))
    }
}
