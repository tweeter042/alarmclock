package io.github.tweeter042.alarmclock.feature.widgets.android

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import io.github.tweeter042.alarmclock.feature.widgets.glance.WidgetMeasure
import io.github.tweeter042.alarmclock.feature.widgets.glance.WidgetText
import io.github.tweeter042.alarmclock.feature.widgets.testing.TestWidgetsApplication
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetClockFont
import io.github.tweeter042.alarmclock.feature.widgets.theme.WidgetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What widgets decide from measured text: it has to hold at the largest font size. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = TestWidgetsApplication::class)
class WidgetMeasureTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun measure(theme: ThemeId = ThemeId.MINIMAL) = WidgetMeasure(context, WidgetStyle.of(theme))

    @Test
    fun `text is measured like a text view line`() {
        val m = measure()
        val caption = m.textHeight(WidgetText.Caption, "in 8 h 30 min")
        // A 12 sp line with font padding is about 1.3 times as tall as its text size.
        assertTrue("caption $caption", caption in 14f..18f)
        assertTrue(m.textWidth("in 8 h 30 min", WidgetText.Caption) > m.textWidth("in 8 h", WidgetText.Caption))
        // Capital labels are measured as they are shown.
        val brutal = measure(ThemeId.BRUTAL)
        assertTrue(brutal.textWidth("skip", WidgetText.Button) > m.textWidth("skip", WidgetText.Button))
    }

    @Test
    @Config(fontScale = 2.0f)
    fun `everything grows with the font size`() {
        val m = measure()
        assertEquals(2f, m.fontScale, 0.001f)
        assertEquals(24f, m.textSize(WidgetText.Caption), 0.001f)
        assertTrue(m.textHeight(WidgetText.Caption, "in 8 h 30 min") > 30f)
        assertTrue(m.minTime() > 30f)
    }

    @Test
    fun `buttons keep their padding and text size while they fit`() {
        val m = measure()
        val fit = m.buttonFit(listOf("10 min"), maxWidth = 120f, maxHeight = 60f)
        assertEquals(8f, fit.verticalPadding, 0.001f)
        assertEquals(13f, fit.textSizeDp, 0.001f)
    }

    @Test
    @Config(fontScale = 2.0f)
    fun `tight buttons lose padding first, then text size, never below 100 percent`() {
        val m = measure()
        val roomy = m.buttonFit(listOf("20"), maxWidth = 80f, maxHeight = 80f)
        assertEquals(8f, roomy.verticalPadding, 0.001f)
        assertEquals(26f, roomy.textSizeDp, 0.001f)
        val lower = m.buttonFit(listOf("20"), maxWidth = 80f, maxHeight = 44f)
        assertTrue(lower.verticalPadding < 8f)
        assertTrue(lower.textSizeDp in 13f..26f)
        val tiny = m.buttonFit(listOf("20"), maxWidth = 10f, maxHeight = 10f)
        assertEquals(13f, tiny.textSizeDp, 0.001f)
    }

    @Test
    fun `am pm keeps its size at 100 percent`() {
        val fit = measure().fitTime(WidgetClockFont.INTER, "7:00", "AM", maxWidth = 300f, maxHeight = 40f, maxDp = 44f)
        assertEquals(14f, fit.amPmDp, 0.001f)
    }

    @Test
    @Config(fontScale = 2.0f)
    fun `with large text am pm follows a small time but never shrinks below 100 percent`() {
        val m = measure()
        val small = m.fitTime(WidgetClockFont.INTER, "7:00", "AM", maxWidth = 300f, maxHeight = 30f, maxDp = 44f)
        assertTrue("${small.amPmDp}", small.amPmDp < 28f && small.amPmDp >= 14f)
        val big = m.fitTime(WidgetClockFont.INTER, "7:00", "AM", maxWidth = 400f, maxHeight = 120f, maxDp = 96f)
        assertEquals(28f, big.amPmDp, 0.001f)
        // Without AM/PM the time takes the whole width.
        val h24 = m.fitTime(WidgetClockFont.INTER, "07:00", null, maxWidth = 100f, maxHeight = 200f, maxDp = 96f)
        assertEquals(0f, h24.amPmDp, 0.001f)
    }
}
