package io.github.tweeter042.alarmclock.core.designsystem.clock

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * AM/PM labels at 200 % text. Clock sizes are in dp, and Android scales sp non-linearly, so a
 * label size computed as "digit sp × ratio" renders far larger than the room measured for it
 * (Brutal's hero clock showed "A" instead of "AM"). Labels must be sized from pixels.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text measurement
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
class ClockLabelSizingTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun labelSizeIsTheDigitPixelsTimesTheRatioAtAnyScale() {
        // size, expected label px, actual font px, actual line height px
        val sizes = mutableListOf<List<Any>>()
        var spArithmeticPx = 0f
        var heroLabelPx = 0f
        compose.setContent {
            val density = LocalDensity.current
            ClockSize.entries.forEach { size ->
                val digitPx = with(density) { size.fontSizeDp.dp.toPx() }
                val style = density.clockLabelStyle(TextStyle.Default, digitPx, size, "AM")
                sizes += listOf(size, digitPx * size.labelRatio(), with(density) { style.fontSize.toPx() }, with(density) { style.lineHeight.toPx() })
            }
            val heroPx = with(density) { ClockSize.Hero.fontSizeDp.dp.toPx() }
            heroLabelPx = heroPx * ClockSize.Hero.labelRatio()
            spArithmeticPx = with(density) { (heroPx.toSp() * ClockSize.Hero.labelRatio()).toPx() }
        }
        compose.waitForIdle()
        sizes.forEach { (size, expected, font, line) ->
            assertEquals("$size font", expected as Float, font as Float, 0.5f)
            assertEquals("$size line height", expected * 1.3f, line as Float, 0.5f)
        }
        // The test runs with the platform's non-linear scaling: the old sp arithmetic would be
        // far off here, so the assertions above are meaningful.
        assertTrue("sp arithmetic gives $spArithmeticPx px, pixels give $heroLabelPx px", spArithmeticPx > heroLabelPx * 1.25f)
    }

    @Test
    fun labelFitsBesideTheFittedDigitsInEveryTheme() {
        val results = mutableListOf<LabelFit>()
        compose.setContent {
            ThemeId.entries.forEach { themeId ->
                AlarmClockTheme(
                    appearance = AppearanceSettings(themeId = themeId),
                    accessibility = AccessibilitySettings(reduceMotion = true),
                    forceDark = !ThemeCatalog.theme(themeId).supportsLight,
                ) {
                    results += measureLabelFit(themeId, "10:08", "AM", ClockSize.Hero, widthDp = 379f)
                    results += measureLabelFit(themeId, "10:08", "PM", ClockSize.Large, widthDp = 300f)
                    results += measureLabelFit(themeId, "11:59", "PM", ClockSize.Compact, widthDp = 260f)
                }
            }
        }
        compose.waitForIdle()
        assertEquals(ThemeId.entries.size * 3, results.size)
        results.forEach { fit ->
            assertTrue("${fit.where}: label wraps or overflows (${fit.lines} lines, overflow ${fit.overflow})", fit.lines == 1 && !fit.overflow)
        }
        // With sp arithmetic, at least the big clocks of some themes would lose part of the label.
        assertTrue(results.any { it.oldWouldClip })
    }

    private data class LabelFit(val where: String, val lines: Int, val overflow: Boolean, val oldWouldClip: Boolean)

    /**
     * Lays the clock out like PlainClockFace / ClockWithLabel do: digits fitted to the width, a gap
     * of 0.1 × the digit size, and the label in the room that is left.
     */
    @Composable
    private fun measureLabelFit(themeId: ThemeId, digits: String, amPm: String, size: ClockSize, widthDp: Float): LabelFit {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val typography = AppTheme.typography
        val style = typography.clock
        val label = typography.clockLabel
        val maxW = with(density) { widthDp.dp.toPx() }
        val nominal = with(density) { size.fontSizeDp.dp.toPx() }
        val px = if (size.fitWidth) {
            val needed = measurer.widthOf(digits, style, nominal, density) +
                measurer.widthOf(amPm, density.clockLabelStyle(label, nominal, size, amPm)) + nominal * 0.12f
            fittedFontPx(nominal, needed, maxW)
        } else {
            nominal
        }
        val room = maxW - measurer.widthOf(digits, style, px, density) - px * 0.1f
        val fit = measurer.measureIn(amPm, density.clockLabelStyle(label, px, size, amPm), room)
        val old = measurer.measureIn(amPm, label.copy(fontSize = with(density) { px.toSp() } * size.labelRatio()), room)
        return LabelFit("$themeId $size", fit.first, fit.second, old.first > 1 || old.second)
    }

    private fun TextMeasurer.measureIn(text: String, style: TextStyle, widthPx: Float): Pair<Int, Boolean> {
        val layout = measure(text, style, maxLines = 1, constraints = Constraints(maxWidth = widthPx.toInt().coerceAtLeast(0)))
        // maxLines = 1 hides a wrapped second line: a label that needed to wrap is cut.
        val unbounded = measure(text, style, constraints = Constraints(maxWidth = widthPx.toInt().coerceAtLeast(0)))
        return unbounded.lineCount to (layout.didOverflowWidth || layout.hasVisualOverflow)
    }
}
