package io.github.tweeter042.alarmclock.feature.widgets.screenshot

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.alarm.Alarm
import io.github.tweeter042.alarmclock.core.model.entity.TimerModel
import io.github.tweeter042.alarmclock.core.model.entity.TimerState
import io.github.tweeter042.alarmclock.core.model.settings.NumeralStyle
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.core.model.time.AlarmTime
import io.github.tweeter042.alarmclock.feature.widgets.glance.AlarmToggleContent
import io.github.tweeter042.alarmclock.feature.widgets.glance.TimerPresetsContent
import io.github.tweeter042.alarmclock.feature.widgets.glance.WidgetSamples
import io.github.tweeter042.alarmclock.feature.widgets.model.AlarmToggleMapper
import io.github.tweeter042.alarmclock.feature.widgets.model.TimerWidgetMapper
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Counts on the widgets ("N more") follow the numerals the user chose, like the times beside them. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "th-w411dp-h891dp-xxhdpi", application = TestWidgetsApplication::class)
class WidgetNumeralsTest {

    private val settings = Board.settings(ThemeId.MINIMAL, dark = false, use24h = true, numerals = NumeralStyle.THAI)

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone(Board.clock.zone))
    }

    private fun texts(shot: WidgetShot): List<String> {
        var found = emptyList<String>()
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> found = texts(WidgetShots.render(activity, settings, shot)) }
        }
        return found
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test
    fun `the alarm switches say how many more in Thai numerals`() {
        val shown = texts(
            WidgetShot("Alarm switches 2×2", WidgetShots.TwoByTwo) {
                val alarms = (1..6).map { Alarm(id = it.toLong(), time = AlarmTime(4 + it, 15)) }
                AlarmToggleContent(AlarmToggleMapper.map(alarms, emptyList(), Board.now), settings, Board.now, Board.clock.zone)
            },
        )
        val more = shown.single { it.endsWith("รายการในแอป") }
        assertTrue(more, Regex("อีก [๑-๙][๐-๙]* รายการในแอป").matches(more))
        // The times beside it use the same digits.
        assertTrue(shown.toString(), shown.any { it.contains("๐๕:๑๕") })
    }

    @Test
    fun `the timer presets say how many more timers run in Thai numerals`() {
        val running = (1..3).map { i ->
            TimerModel(id = i.toLong(), label = "", durationMs = 10 * 60_000L, state = TimerState.RUNNING, endAt = Board.now + i * 60_000L)
        }
        val shown = texts(
            WidgetShot("Timer presets 4×2", WidgetShots.FourByTwo) {
                val context = androidx.glance.LocalContext.current
                TimerPresetsContent(TimerWidgetMapper.map(running, WidgetSamples.presets(context)), settings, Board.now, android.os.SystemClock.elapsedRealtime())
            },
        )
        assertEquals("อีก ๑ ตัว", shown.single { it.startsWith("อีก ") })
    }
}
