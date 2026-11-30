package io.github.tweeter042.alarmclock.core.designsystem.font

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.tweeter042.alarmclock.core.designsystem.R
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Imported fonts without Thai letters set Thai text in the theme's Thai font (SPEC §13: every
 * selectable font contains Thai or is paired with a Thai font), like the bundled Latin fonts.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ImportedThaiFallbackTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val resolver = createFontFamilyResolver(context)

    @After
    fun cleanUp() {
        CustomFonts.directory(context).deleteRecursively()
    }

    private fun fontFile(resId: Int, name: String): File {
        val file = File(context.cacheDir, name)
        context.resources.openRawResource(resId).use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    private fun typeface(family: FontFamily, weight: FontWeight = FontWeight.Normal): Typeface =
        resolver.resolve(family, weight).value as Typeface

    private fun width(typeface: Typeface, text: String): Float =
        Paint().apply { this.typeface = typeface; textSize = 48f }.measureText(text)

    @Test
    fun theCharacterMapTellsLatinFontsFromThaiFonts() {
        assertEquals(false, FontCoverage.supportsThai(fontFile(R.font.inter_400, "inter.ttf")))
        assertEquals(false, FontCoverage.supportsThai(fontFile(R.font.jetbrains_mono_400, "mono.ttf")))
        assertEquals(true, FontCoverage.supportsThai(fontFile(R.font.noto_sans_thai_400, "noto.ttf")))
        assertEquals(true, FontCoverage.supportsThai(fontFile(R.font.prompt_400, "prompt.ttf")))
        assertEquals(true, FontCoverage.supportsThai(fontFile(R.font.ibm_plex_sans_thai_looped_400, "looped.ttf")))
        // Not fonts, or cut short: unknown.
        assertNull(FontCoverage.supportsThai(File(context.cacheDir, "notes.txt").apply { writeText("hello, this is not a font") }))
        val inter = fontFile(R.font.inter_400, "whole.ttf").readBytes()
        assertNull(FontCoverage.supportsThai(File(context.cacheDir, "cut.ttf").apply { writeBytes(inter.copyOf(600)) }))
    }

    @Test
    fun importedFontsKnowWhetherTheyHaveThai() = runTest {
        val latin = CustomFonts.import(context, Uri.fromFile(fontFile(R.font.inter_400, "Latin Only.ttf"))).getOrThrow()
        val thai = CustomFonts.import(context, Uri.fromFile(fontFile(R.font.sarabun_400, "With Thai.ttf"))).getOrThrow()
        assertFalse(latin.supportsThai)
        assertTrue(thai.supportsThai)
        assertEquals(mapOf(latin.id to false, thai.id to true), CustomFonts.list(context).associate { it.id to it.supportsThai })
    }

    @Test
    fun thaiTextInALatinImportedFontComesFromTheThemesThaiFont() = runTest {
        val font = CustomFonts.import(context, Uri.fromFile(fontFile(R.font.inter_400, "Brand.ttf"))).getOrThrow()
        // A theme whose text font is Prompt (Thai-capable): Thai comes from Prompt.
        val family = FontFamilies.resolve(context, font.id, "prompt")
        assertTrue((family as FontListFontFamily).fonts.all { it is AndroidFont })
        val paired = typeface(family)
        val prompt = typeface(FontFamilies.bundled("prompt")!!)
        val alone = Typeface.Builder(CustomFonts.fileFor(context, font.id)!!).build()
        // No spaces: the imported font has its own space, which it keeps.
        val thai = "อรุณสวัสดิ์ตื่นนอนได้แล้ว"
        assertEquals("Thai is set in Prompt", width(prompt, thai), width(paired, thai), 0.5f)
        assertNotEquals("not in whatever the system falls back to", width(alone, thai), width(paired, thai), 0.5f)
        // Latin text stays in the imported font.
        assertEquals(width(alone, "Good morning, 07:30"), width(paired, "Good morning, 07:30"), 0.5f)
    }

    @Test
    fun theThaiFontFollowsTheTheme() {
        assertEquals("prompt", FontFamilies.importedThaiFontId("prompt"))
        // Latin-only theme fonts lend their own Thai partner.
        assertEquals("ibm_plex_sans_thai_looped", FontFamilies.importedThaiFontId("jetbrains_mono"))
        assertEquals("chakra_petch", FontFamilies.importedThaiFontId("vt323"))
        // Unknown ids: Noto Sans Thai.
        assertEquals(FontFamilies.DEFAULT_THAI_FONT_ID, FontFamilies.importedThaiFontId("no_such_font"))
    }

    @Test
    fun boldThaiUsesTheBoldThaiFont() = runTest {
        val font = CustomFonts.import(context, Uri.fromFile(fontFile(R.font.inter_400, "Brand.ttf"))).getOrThrow()
        val family = FontFamilies.resolve(context, font.id, "prompt")
        val thai = "อรุณสวัสดิ์"
        val boldPrompt = typeface(FontFamilies.bundled("prompt")!!, FontWeight.Bold)
        assertEquals(width(boldPrompt, thai), width(typeface(family, FontWeight.Bold), thai), 0.5f)
    }

    @Test
    fun screenshotOfThaiInAnImportedLatinFont() = runTest {
        val font = CustomFonts.import(context, Uri.fromFile(fontFile(R.font.jetbrains_mono_400, "Code Font.ttf"))).getOrThrow()
        // Terminal's text font is JetBrains Mono-like: its Thai partner is IBM Plex Sans Thai Looped.
        val family = FontFamilies.resolve(context, font.id, "ibm_plex_mono")
        captureRoboImage("build/screenshots-out/imported_font_thai_partner.png") {
            Column(Modifier.background(Color.White).padding(16.dp)) {
                listOf(FontWeight.Normal, FontWeight.Bold).forEach { weight ->
                    Text("Wake up 07:30 ตื่นนอนได้แล้ว", fontFamily = family, fontWeight = weight, fontSize = 24.sp, color = Color.Black)
                }
                Text("Theme font alone: ตื่นนอนได้แล้ว", fontFamily = FontFamilies.bundled("ibm_plex_sans_thai_looped"), fontSize = 24.sp, color = Color.Black)
            }
        }
    }

    @Test
    fun aDeletedImportIsForgotten() = runTest {
        val font = CustomFonts.import(context, Uri.fromFile(fontFile(R.font.inter_400, "Gone.ttf"))).getOrThrow()
        FontFamilies.resolve(context, font.id, "prompt")
        assertTrue(CustomFonts.delete(context, font.id))
        // Falls back to the theme font once the file is gone.
        assertEquals(FontFamilies.bundled("prompt"), FontFamilies.resolve(context, font.id, "prompt"))
    }
}
