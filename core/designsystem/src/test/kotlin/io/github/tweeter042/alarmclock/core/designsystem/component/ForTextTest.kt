package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** `TextStyle.forText`: Thai is never letter-spaced or slanted; other text keeps the theme's style. */
class ForTextTest {

    /** A widely tracked label like Paper's (0.12 em), slanted. */
    private val tracked = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, letterSpacing = 0.12.em)

    @Test
    fun thaiLosesTrackingAndSlantOnly() {
        val style = tracked.forText("เปิด")
        assertEquals(TextUnit.Unspecified, style.letterSpacing)
        assertEquals(FontStyle.Normal, style.fontStyle)
        assertEquals(tracked.copy(letterSpacing = TextUnit.Unspecified, fontStyle = FontStyle.Normal), style)
    }

    @Test
    fun anyThaiCharacterCounts() {
        // An English label around a Thai alarm name, and Thai digits.
        assertEquals(TextUnit.Unspecified, tracked.forText("Ringing · ประชุม").letterSpacing)
        assertEquals(TextUnit.Unspecified, tracked.forText("๐๖:๓๐").letterSpacing)
    }

    @Test
    fun otherTextKeepsTheStyle() {
        assertSame(tracked, tracked.forText("Open"))
        assertSame(tracked, tracked.forText("06:30"))
        assertSame(tracked, tracked.forText(""))
    }
}
