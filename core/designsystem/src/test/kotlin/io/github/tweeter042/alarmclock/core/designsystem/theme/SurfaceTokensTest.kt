package io.github.tweeter042.alarmclock.core.designsystem.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** SurfaceTokens: the design languages' shapes as plain numbers, in step with the Compose tokens. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SurfaceTokensTest {

    private val fonts = ResolvedFonts(FontFamily.Default, FontFamily.Default, FontFamily.Default)

    @Test
    fun matchesTheComposeTokensOfEveryTheme() {
        for (themeId in ThemeId.entries) for (dark in listOf(false, true)) for (hc in listOf(false, true)) {
            val palette = ThemeCatalog.theme(themeId).palettes.first()
            val t = buildThemeTokens(themeId, palette.id, if (dark) palette.dark else palette.light, dark, false, fonts, AccessibilitySettings(highContrast = hc))
            val s = SurfaceTokens.of(themeId, isDark = dark, highContrast = hc)
            val where = "$themeId dark=$dark hc=$hc"
            assertEquals(where, t.border.width.value, s.borderWidthDp)
            assertEquals(where, t.border.style == BorderStyle.Dashed, s.borderDashed)
            assertEquals(where, t.border.outlineFilledControls, s.outlineFilledControls)
            assertEquals(where, t.traits.cardFill == CardFill.Frosted, s.frosted)
            assertEquals(where, cornerSpecOf(t.shapes.card), s.card)
            assertEquals(where, cornerSpecOf(t.shapes.button), s.control)
            when (val shadow = t.shadow) {
                ShadowSpec.None -> assertEquals(where, SurfaceShadow.None, s.shadow)
                is ShadowSpec.Soft -> assertEquals(where, SurfaceShadow.Soft(shadow.radius.value, shadow.offsetY.value), s.shadow)
                is ShadowSpec.HardOffset -> assertEquals(where, SurfaceShadow.Hard(shadow.x.value, shadow.y.value), s.shadow)
                is ShadowSpec.Glow -> assertEquals(where, SurfaceShadow.Glow(shadow.radius.value), s.shadow)
            }
        }
    }

    @Test
    fun signatureValues() {
        val brutal = SurfaceTokens.of(ThemeId.BRUTAL)
        assertEquals(CornerSpec(CornerKind.Square, 0f), brutal.card)
        assertEquals(2.5f, brutal.borderWidthDp)
        assertEquals(SurfaceShadow.Hard(5f, 5f), brutal.shadow)
        assertTrue(brutal.hasHardShadow)
        assertTrue(brutal.outlineFilledControls)

        val minimal = SurfaceTokens.of(ThemeId.MINIMAL)
        assertEquals(CornerSpec(CornerKind.Rounded, 22f), minimal.card)
        assertEquals(CornerKind.Pill, minimal.control.kind)
        assertEquals(1f, minimal.borderWidthDp)
        assertFalse(minimal.hasHardShadow)

        assertEquals(SurfaceShadow.Hard(0f, 3f), SurfaceTokens.of(ThemeId.RETRO_LCD).shadow)
        assertEquals(CornerSpec(CornerKind.Rounded, 6f), SurfaceTokens.of(ThemeId.RETRO_LCD).control)

        val neon = SurfaceTokens.of(ThemeId.NEON)
        assertEquals(CornerSpec(CornerKind.Cut, 14f), neon.card)
        assertEquals(CornerSpec(CornerKind.Cut, 10f), neon.control)
        assertTrue(neon.shadow is SurfaceShadow.Glow)

        val pixel = SurfaceTokens.of(ThemeId.PIXEL)
        assertEquals(CornerSpec(CornerKind.Stepped, 8f), pixel.card)
        assertEquals(3f, pixel.borderWidthDp)
        assertEquals(SurfaceShadow.Hard(4f, 4f), pixel.shadow)

        assertTrue(SurfaceTokens.of(ThemeId.TERMINAL).borderDashed)
        val glass = SurfaceTokens.of(ThemeId.GLASS)
        assertTrue(glass.frosted)
        assertTrue(glass.shadow is SurfaceShadow.Soft)
        assertEquals(SurfaceShadow.None, SurfaceTokens.of(ThemeId.GLASS, isDark = true).shadow)
        assertEquals(0f, SurfaceTokens.of(ThemeId.MATERIAL_YOU).borderWidthDp)
        assertEquals(1.5f, SurfaceTokens.of(ThemeId.MATERIAL_YOU, highContrast = true).borderWidthDp)
    }

    @Test
    fun uniformRadiusForRemoteViews() {
        assertEquals(22f, SurfaceTokens.of(ThemeId.MINIMAL).card.uniformRadiusDp)
        assertEquals(CornerSpec.PILL_RADIUS_DP, SurfaceTokens.of(ThemeId.MINIMAL).control.uniformRadiusDp)
        assertEquals(0f, SurfaceTokens.of(ThemeId.BRUTAL).card.uniformRadiusDp)
        // Stepped pixel corners stay square, cut corners get a small angular radius.
        assertEquals(0f, SurfaceTokens.of(ThemeId.PIXEL).card.uniformRadiusDp)
        assertEquals(6.5f, SurfaceTokens.of(ThemeId.NEON).card.uniformRadiusDp)
        assertEquals(4.5f, SurfaceTokens.of(ThemeId.NEON).control.uniformRadiusDp)
        assertEquals(2f, SurfaceTokens.of(ThemeId.PAPER).card.uniformRadiusDp)
    }

    @Test
    fun readsEveryKindOfShape() {
        assertEquals(CornerSpec(CornerKind.Square, 0f), cornerSpecOf(RectangleShape))
        assertEquals(CornerSpec(CornerKind.Square, 0f), cornerSpecOf(RoundedCornerShape(0.dp)))
        assertEquals(CornerSpec(CornerKind.Pill, 0f), cornerSpecOf(CircleShape))
        assertEquals(CornerSpec(CornerKind.Rounded, 12f), cornerSpecOf(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)))
        assertEquals(CornerSpec(CornerKind.Cut, 8f), cornerSpecOf(CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)))
        assertEquals(CornerSpec(CornerKind.Stepped, 12f), cornerSpecOf(PixelCornerShape(4.dp, steps = 3)))
        // A proportional radius below a pill: its size on a one-line (48 dp) control.
        assertEquals(CornerSpec(CornerKind.Rounded, 12f), cornerSpecOf(RoundedCornerShape(25)))
    }
}
