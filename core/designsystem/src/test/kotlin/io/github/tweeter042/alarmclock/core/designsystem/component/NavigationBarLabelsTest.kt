package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.text.BreakIterator
import java.util.Locale

/**
 * The bottom bar's labels on a 384 dp wide phone (the Galaxy S24 Ultra's default width) in all 12
 * themes, English and Thai, at 100 %, 130 % and 200 % text, with the app's own tab labels, each
 * long label once selected (bold, Terminal's brackets) and once not: every label is shown whole (no
 * ellipsis, no lost line, no word split across lines), neighbouring labels keep a clear gap, the
 * icons stay in line (each tab has a badge, which sits on its icon), the label style grows no
 * further than [NavLabelMaxScale] and every tab stays a ≥ 48 dp touch target. At 100 % labels keep
 * to one line; with larger text they wrap between words, so "นาฬิกาจับเวลา" takes two lines
 * instead of shrinking. A label is drawn at its full size whenever every word fits its tab at that
 * size; only a word too wide for it (such as "STOPWATCH") makes it shrink, never the tab's height.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text measurement
@Config(sdk = [35], qualifiers = "w384dp-h3000dp-xxhdpi")
class NavigationBarLabelsTest {

    @get:Rule
    val compose = createComposeRule()

    private val english = listOf("Alarms", "World clock", "Timer", "Stopwatch", "Sleep")
    private val thai = listOf("การปลุก", "นาฬิกาโลก", "ตัวจับเวลา", "นาฬิกาจับเวลา", "การนอน")

    @Test
    fun englishAt100Percent() = check(english, maxLines = 1)

    @Test
    @Config(fontScale = 1.3f)
    fun englishAt130Percent() = check(english, maxLines = 2)

    @Test
    @Config(fontScale = 2.0f)
    fun englishAt200Percent() = check(english, maxLines = 2)

    @Test
    @Config(qualifiers = "+th")
    fun thaiAt100Percent() = check(thai, maxLines = 1)

    @Test
    @Config(qualifiers = "+th", fontScale = 1.3f)
    fun thaiAt130Percent() = check(thai, maxLines = 2, longestWraps = true)

    @Test
    @Config(qualifiers = "+th", fontScale = 2.0f)
    fun thaiAt200Percent() = check(thai, maxLines = 2, longestWraps = true)

    @Test
    fun at100PercentLabelsKeepTheThemesSizeOnOneLine() {
        val labels = navLabelLayout(TextStyle(fontSize = 12.sp, lineHeight = 17.4.sp), density())
        assertEquals(12.sp, labels.max)
        assertEquals(17.4.sp, labels.lineHeight)
        assertEquals(1, labels.lines)
    }

    @Test
    @Config(fontScale = 2.0f)
    fun at200PercentLabelsStopAt130PercentOnTwoLines() {
        val density = density()
        val labels = navLabelLayout(TextStyle(fontSize = 12.sp, lineHeight = 17.4.sp), density)
        with(density) {
            assertEquals(12f * 1.3f * density.density, labels.max.toPx(), 0.5f)
            assertEquals(12f * 1.3f * NavLabelTwoLineHeight * density.density, labels.lineHeight.toPx(), 0.5f)
            assertEquals(6f * density.density, labels.min.toPx(), 0.5f)
            // The rest of the app keeps scaling: 12 sp itself is far larger at 200 %.
            assertTrue(12.sp.toPx() > labels.max.toPx() * 1.3f)
        }
        assertEquals(2, labels.lines)
    }

    private fun density(): Density {
        lateinit var density: Density
        compose.setContent { density = LocalDensity.current }
        compose.waitForIdle()
        return density
    }

    /** Each theme's bar twice: with the second and with the fourth (longest) tab selected. */
    private fun check(labels: List<String>, maxLines: Int, longestWraps: Boolean = false) {
        val bars = ThemeId.entries.flatMap { themeId -> listOf(1, 3).map { selected -> Bar(themeId, selected) } }
        lateinit var density: Density
        lateinit var measurer: TextMeasurer
        val styles = mutableMapOf<ThemeId, TextStyle>()
        compose.setContent {
            density = LocalDensity.current
            measurer = rememberTextMeasurer()
            Column(Modifier.fillMaxWidth()) {
                bars.forEach { (themeId, selected) ->
                    AlarmClockTheme(
                        appearance = AppearanceSettings(themeId = themeId),
                        accessibility = AccessibilitySettings(reduceMotion = true),
                        forceDark = !ThemeCatalog.theme(themeId).supportsLight,
                    ) {
                        styles[themeId] = AppTheme.typography.labelMedium
                        val icons = listOf(AppIcons.Alarm, AppIcons.WorldClock, AppIcons.Hourglass, AppIcons.Stopwatch, AppIcons.Bedtime)
                        AppNavigationBar {
                            labels.forEachIndexed { i, label ->
                                AppNavigationItem(
                                    selected = i == selected,
                                    onClick = {},
                                    icon = icons[i],
                                    label = label,
                                    badgeCount = i + 1,
                                    modifier = Modifier.testTag("${Bar(themeId, selected)}/$i"),
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val gapPx = with(density) { (NavLabelSidePadding * 2).toPx() }
        val targetPx = with(density) { 48.dp.toPx() }
        bars.forEach { bar ->
            val themeId = bar.themeId
            val style = styles.getValue(themeId)
            val capPx = style.fontSize.value * NavLabelMaxScale * density.density
            val sizes = navLabelLayout(style, density)
            val shown = labels.indices.map { i ->
                val where = "$bar \"${labels[i]}\""
                val tab = compose.onNode(hasTestTag("$bar/$i"), useUnmergedTree = true).fetchSemanticsNode()
                assertTrue("$where: tab ${tab.size}", tab.size.width >= targetPx && tab.size.height >= targetPx)
                val text = labelNode("$bar/$i", labels[i])
                val layout = layoutOf(text)
                assertTrue("$where: ${layout.lineCount} lines", layout.lineCount in 1..maxLines)
                assertTrue("$where: ellipsized", (0 until layout.lineCount).none { layout.isLineEllipsized(it) })
                assertFalse("$where: overflows", layout.hasVisualOverflow)
                // No word is wider than the line, so the line breaker split none; Latin lines also end
                // between words. (Thai words are found by dictionary, and the JVM's and the device's
                // dictionaries differ on compounds such as "จับเวลา", so only the width is checked.)
                assertTrue("$where: a word is split", layout.multiParagraph.intrinsics.minIntrinsicWidth <= layout.size.width)
                if (!hasThai(labels[i])) {
                    assertTrue("$where: split at ${lineEnds(layout)}", lineEnds(layout).all { breaks(layout).isBoundary(it) })
                }
                // The style handed to the label (its size before auto-sizing) stays within the cap.
                val fontPx = with(density) { layout.layoutInput.style.fontSize.toPx() }
                assertTrue("$where: the label style's ${fontPx}px exceeds the cap ${capPx}px", fontPx <= capPx + 1f)
                if (longestWraps && i == 3) assertEquals("$where: lines", 2, layout.lineCount)
                // The size it is drawn at, read from the drawn text's width: the full size whenever every
                // word fits the tab at that size in the lines the tab has (measured here without the
                // tab's height, which must not be what shrinks a label), and never more.
                val full = measurer.measure(
                    layout.layoutInput.text,
                    layout.layoutInput.style.copy(fontSize = sizes.max),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = sizes.lines,
                    constraints = Constraints(maxWidth = layout.layoutInput.constraints.maxWidth),
                )
                val fitsAtFullSize = !full.hasVisualOverflow &&
                    (0 until full.lineCount).none { full.isLineEllipsized(it) } &&
                    full.multiParagraph.intrinsics.minIntrinsicWidth <= layout.layoutInput.constraints.maxWidth
                if (maxLines > 1 && keepsFullSize(themeId, labels[i])) {
                    assertTrue("$where: a word is wider than the tab at the full size", fitsAtFullSize)
                }
                val drawnWidth = layout.multiParagraph.intrinsics.maxIntrinsicWidth
                val fullWidth = full.multiParagraph.intrinsics.maxIntrinsicWidth
                assertTrue("$where: drawn larger than its full size", drawnWidth <= fullWidth + 1f)
                if (fitsAtFullSize) {
                    assertEquals("$where: shrunk to ${drawnWidth / fullWidth} though every word fits", fullWidth, drawnWidth, 1f)
                }
                Shown(text, layout, tab, badge = badgeNode("$bar/$i", "${i + 1}"))
            }
            // Every icon (its badge) sits at one height, to the pixel (a bold or bracketed label's line
            // can be a pixel shorter).
            val icons = shown.map { it.badge.boundsInRoot.top }
            assertTrue("$bar: icons at $icons", icons.max() - icons.min() <= 1f)
            assertEquals("$bar: tab heights", 1, shown.map { it.tab.size.height }.distinct().size)
            shown.zipWithNext().forEachIndexed { i, (a, b) ->
                val gap = b.left - a.right
                assertTrue("$bar: \"${labels[i]}\" and \"${labels[i + 1]}\" are ${gap}px apart", gap >= gapPx)
            }
        }
    }

    private data class Bar(val themeId: ThemeId, val selected: Int) {
        override fun toString() = "$themeId-$selected"
    }

    /**
     * Labels drawn at their full size with large text, wrapping onto two lines where they need to
     * rather than shrinking, as each of their words fits its tab: in every theme but for Paper's
     * "WORLD CLOCK", whose capitals are tracked so widely that "WORLD" alone is wider than the tab
     * (like "STOPWATCH" in most themes).
     */
    private fun keepsFullSize(themeId: ThemeId, label: String): Boolean = when (label) {
        "World clock" -> themeId != ThemeId.PAPER
        "นาฬิกาโลก", "ตัวจับเวลา", "นาฬิกาจับเวลา" -> true
        else -> false
    }

    /** The label of the tab tagged [tab], whole as the theme shows it. */
    private fun labelNode(tab: String, label: String): SemanticsNode =
        compose.onAllNodes(
            hasAnyAncestor(hasTestTag(tab)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().single { node ->
            node.config[SemanticsProperties.Text].any { it.text.contains(label, ignoreCase = true) }
        }

    /** The badge on the icon of the tab tagged [tab]. */
    private fun badgeNode(tab: String, count: String): SemanticsNode =
        compose.onAllNodes(hasAnyAncestor(hasTestTag(tab)) and hasText(count), useUnmergedTree = true).fetchSemanticsNodes().single()

    /** Where the label's lines end, but the last. */
    private fun lineEnds(layout: TextLayoutResult): List<Int> = (0 until layout.lineCount - 1).map { layout.getLineEnd(it) }

    /** Line-break opportunities of the label's text. */
    private fun breaks(layout: TextLayoutResult): BreakIterator =
        BreakIterator.getLineInstance(Locale.getDefault()).apply { setText(layout.layoutInput.text.text) }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.single()
    }

    /** A label's glyphs, left and right edge in the root (pixels), its tab and the tab's badge. */
    private class Shown(text: SemanticsNode, layout: TextLayoutResult, val tab: SemanticsNode, val badge: SemanticsNode) {
        val left = text.boundsInRoot.left + (0 until layout.lineCount).minOf { layout.getLineLeft(it) }
        val right = text.boundsInRoot.left + (0 until layout.lineCount).maxOf { layout.getLineRight(it) }
    }
}
