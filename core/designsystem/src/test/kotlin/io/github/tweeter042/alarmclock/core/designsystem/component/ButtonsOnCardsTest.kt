package io.github.tweeter042.alarmclock.core.designsystem.component

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.designsystem.theme.AlarmClockTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.designsystem.theme.ColorContrast
import io.github.tweeter042.alarmclock.core.model.settings.AccessibilitySettings
import io.github.tweeter042.alarmclock.core.model.settings.AppearanceSettings
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Buttons stay visible on the cards they sit on, in every theme and palette: Terminal's Emphasis
 * card is filled with the primary colour, which a primary button used to melt into (the ringing
 * timer's Stop looked like bare text while the tonal "+1 min" looked like the main action).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ButtonsOnCardsTest {

    @get:Rule
    val compose = createComposeRule()

    /** One button style as drawn on one card, with what is behind it. */
    private data class Sample(
        val where: String,
        val variant: AppButtonVariant,
        val style: ButtonColors,
        val container: Color,
        val cardContent: Color,
        val primary: Color,
    )

    private fun collect(themes: List<ThemeId> = ThemeId.entries, variants: List<AppCardVariant> = AppCardVariant.entries): List<Sample> {
        val samples = mutableListOf<Sample>()
        compose.setContent {
            themes.forEach { themeId ->
                val info = ThemeCatalog.theme(themeId)
                info.palettes.forEach { palette ->
                    (if (info.supportsLight) listOf(false, true) else listOf(true)).forEach { dark ->
                        listOf(false, true).forEach { highContrast ->
                            AlarmClockTheme(
                                appearance = AppearanceSettings(themeId = themeId),
                                accessibility = AccessibilitySettings(highContrast = highContrast, reduceMotion = true),
                                forceDark = dark,
                                paletteOverride = palette.id,
                            ) {
                                variants.forEach { card ->
                                    AppCard(variant = card) {
                                        Record("$themeId/${palette.id} dark=$dark hc=$highContrast $card", samples)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        return samples
    }

    @Composable
    private fun Record(where: String, into: MutableList<Sample>) {
        val container = LocalContainerColor.current
        val content = LocalContentColor.current
        val primary = AppTheme.colors.primary
        AppButtonVariant.entries.forEach { variant ->
            into += Sample(where, variant, buttonStyle(variant, enabled = true), container, content, primary)
        }
    }

    private val Sample.solidFill: Color? get() = (style.fill as? SolidColor)?.value
    private val Sample.edgeVisible: Boolean
        get() = style.border?.let { it.width.value > 0f && ColorContrast.ratio(it.color, container) >= 1.5f } == true

    @Test
    fun aPrimaryButtonNeverMeltsIntoItsCard() {
        val melted = collect().filter { it.variant == AppButtonVariant.Primary }.filter { s ->
            val fill = s.solidFill ?: return@filter false
            fill.alpha == 1f && !s.edgeVisible && ColorContrast.ratio(fill, s.container) < 1.5f
        }
        assertTrue("primary buttons without a visible container: ${melted.map { it.where }}", melted.isEmpty())
    }

    @Test
    fun labelsReadOnWhatIsBehindThem() {
        val unreadable = collect().filter { s ->
            val behind = s.solidFill?.takeIf { it.alpha == 1f } ?: s.container.takeIf { s.style.fill == null } ?: return@filter false
            ColorContrast.ratio(s.style.content, behind) < 3f
        }
        assertTrue("labels below 3:1: ${unreadable.map { "${it.where} ${it.variant}" }}", unreadable.isEmpty())
    }

    @Test
    fun terminalsEmphasisCardKeepsThePrimaryActionTheStrongest() {
        val samples = collect(themes = listOf(ThemeId.TERMINAL), variants = listOf(AppCardVariant.Emphasis))
        samples.groupBy { it.where }.forEach { (where, card) ->
            val primary = card.single { it.variant == AppButtonVariant.Primary }
            val tonal = card.single { it.variant == AppButtonVariant.Tonal }
            val secondary = card.single { it.variant == AppButtonVariant.Secondary }
            assertEquals("$where: the card is the phosphor colour", primary.primary, primary.container)
            // Stop: the inverse block, the card's ink with the card's colour as text.
            assertEquals(where, primary.cardContent, primary.solidFill)
            assertEquals(where, primary.container, primary.style.content)
            assertTrue(where, ColorContrast.ratio(primary.solidFill!!, primary.container) >= 4.5f)
            // +1 min: an outline (dashed, like Terminal's boxes), not a second dark block.
            assertNull("$where: tonal is outlined", tonal.style.fill)
            assertEquals(where, tonal.cardContent, tonal.style.border?.color)
            assertTrue(where, tonal.style.border!!.dashed)
            // [More]: readable instead of phosphor on phosphor.
            assertEquals(where, secondary.cardContent, secondary.style.content)
            // No text glow on the lit card (a dark halo would smudge the label).
            assertTrue(where, !tonal.style.glow && !secondary.style.glow)
        }
    }

    @Test
    fun outsideAPrimaryCardTerminalButtonsAreUnchanged() {
        collect(themes = listOf(ThemeId.TERMINAL), variants = listOf(AppCardVariant.Default)).forEach { s ->
            when (s.variant) {
                AppButtonVariant.Primary -> assertEquals(s.where, s.primary, s.solidFill)
                AppButtonVariant.Tonal -> assertNotEquals(s.where, null, s.solidFill)
                else -> Unit
            }
        }
    }
}
