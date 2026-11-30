package io.github.tweeter042.alarmclock.core.designsystem.font

import android.content.Context
import android.content.res.Resources
import android.graphics.Typeface
import android.util.Log
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.github.tweeter042.alarmclock.core.model.font.FontCatalog
import io.github.tweeter042.alarmclock.core.model.font.FontIds
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import android.graphics.fonts.FontStyle as PlatformFontStyle

/**
 * Turns font ids from settings into Compose [FontFamily]s backed by the bundled TTF files.
 *
 * - FontCatalog ids ("prompt", "ibm_plex_sans_thai", …) -> every bundled weight of that family.
 * - [FontIds.SYSTEM] -> [FontFamily.Default] (the One UI system font on Galaxy devices).
 * - [FontIds.THEME_DEFAULT] -> the theme's default font id (resolved by the caller).
 * - "custom:<file>" -> a user font imported with [CustomFonts] (files/fonts/<file>).
 *
 * Latin-only families get a stylistically matching Thai partner font appended as a per-glyph
 * fallback (Typeface.CustomFallbackBuilder), so Thai text never drops to a random system font.
 * Imported fonts get the theme's Thai font the same way ([importedThaiFontId]): letters the file
 * lacks — Thai in a Latin-only font — come from it, in every weight the theme asks for.
 */
object FontFamilies {

    private const val TAG = "AlarmClock/Fonts"

    /**
     * Thai partner of every Latin-only bundled family. Chosen for matching proportions and
     * stroke contrast (e.g. Plex Mono pairs with Plex Sans Thai Looped, Playfair with Trirong).
     */
    val thaiPartners: Map<String, String> = mapOf(
        "inter" to "ibm_plex_sans_thai",
        "space_grotesk" to "bai_jamjuree",
        "space_mono" to "ibm_plex_sans_thai_looped",
        "jetbrains_mono" to "ibm_plex_sans_thai_looped",
        "ibm_plex_mono" to "ibm_plex_sans_thai_looped",
        "share_tech_mono" to "chakra_petch",
        "vt323" to "chakra_petch",
        "press_start_2p" to "chakra_petch",
        "silkscreen" to "chakra_petch",
        "orbitron" to "bai_jamjuree",
        "bebas_neue" to "kanit",
        "archivo_black" to "kanit",
        "playfair_display" to "trirong",
        "dm_serif_display" to "chonburi",
        "major_mono_display" to "k2d",
        "monoton" to "mitr",
        "audiowide" to "mitr",
        "oswald" to "kanit",
    )

    /**
     * Heavy display faces exist in a single weight; their Thai partner is shifted up so Thai text
     * is as bold as the Latin glyphs (Archivo Black at 400 pairs with Kanit 700).
     */
    val partnerWeightShift: Map<String, Int> = mapOf(
        "archivo_black" to 300,
        "bebas_neue" to 300,
        "press_start_2p" to 300,
        "audiowide" to 200,
    )

    /** The bundled Thai partner family of a Latin-only font, or null. */
    fun thaiPartner(id: String): FontFamily? = thaiPartners[id]?.let { bundled(it) }

    /** Thai font for imported fonts when the theme font has no Thai partner either. */
    const val DEFAULT_THAI_FONT_ID: String = "noto_sans_thai"

    /**
     * The bundled family that sets Thai next to an imported font, in a theme (or font slot) whose
     * default font is [themeDefaultId]: that font itself when it has Thai letters, else its Thai
     * partner, else [DEFAULT_THAI_FONT_ID]. Shown in the font picker ("Thai: …").
     */
    fun importedThaiFontId(themeDefaultId: String): String = when {
        FontCatalog.byId(themeDefaultId)?.supportsThai == true && isBundled(themeDefaultId) -> themeDefaultId
        else -> thaiPartners[themeDefaultId]?.takeIf { isBundled(it) } ?: DEFAULT_THAI_FONT_ID
    }

    private val cache = ConcurrentHashMap<String, FontFamily>()

    /** Ids of every bundled family (equals the FontCatalog ids). */
    val bundledIds: Set<String> get() = BundledFontFiles.byFamily.keys

    /** True if [id] names a bundled family. */
    fun isBundled(id: String): Boolean = BundledFontFiles.byFamily.containsKey(id)

    /** Weights bundled for [id] (empty if unknown). */
    fun bundledWeights(id: String): List<Int> = BundledFontFiles.byFamily[id].orEmpty().map { it.weight }

    /**
     * Resolves [id] to a font family. [themeDefaultId] is used for [FontIds.THEME_DEFAULT] and as
     * the fallback for ids that no longer exist (e.g. a deleted custom font).
     */
    fun resolve(context: Context?, id: String, themeDefaultId: String): FontFamily = when {
        id == FontIds.SYSTEM -> FontFamily.Default
        id == FontIds.THEME_DEFAULT -> bundled(themeDefaultId) ?: FontFamily.Default
        id.startsWith(FontIds.CUSTOM_PREFIX) -> custom(context, id, importedThaiFontId(themeDefaultId)) ?: resolve(context, FontIds.THEME_DEFAULT, themeDefaultId)
        else -> bundled(id) ?: resolve(context, FontIds.THEME_DEFAULT, themeDefaultId)
    }

    /** Resolved font id: THEME_DEFAULT and unknown ids map to [themeDefaultId]. */
    fun effectiveId(context: Context?, id: String, themeDefaultId: String): String = when {
        id == FontIds.SYSTEM -> id
        id == FontIds.THEME_DEFAULT -> themeDefaultId
        id.startsWith(FontIds.CUSTOM_PREFIX) -> if (CustomFonts.fileFor(context, id)?.exists() == true) id else themeDefaultId
        isBundled(id) -> id
        else -> themeDefaultId
    }

    /** The bundled family for a FontCatalog id, or null. Thread-safe and cached. */
    fun bundled(id: String): FontFamily? {
        cache[id]?.let { return it }
        val files = BundledFontFiles.byFamily[id] ?: return null
        val partnerFiles = thaiPartners[id]?.let { BundledFontFiles.byFamily[it] }
        val supportsThai = FontCatalog.byId(id)?.supportsThai ?: (id in BundledFontFiles.thaiCapable)
        val family = if (partnerFiles == null || supportsThai) {
            FontFamily(files.map { Font(it.resId, FontWeight(it.weight)) })
        } else {
            val shift = partnerWeightShift[id] ?: 0
            val partner = partnerFiles.map { it.resId to (it.weight - shift).coerceIn(1, 1000) }
            FontFamily(files.map { PairedFont(it.resId, FontWeight(it.weight), partner) })
        }
        return cache.putIfAbsent(id, family) ?: family
    }

    /**
     * An imported font with [thaiFontId]'s files as per-glyph fallback. The file has one weight;
     * the family offers [IMPORTED_WEIGHTS] so bold text gets the bold Thai font (the imported
     * glyphs are emboldened by the platform), and Thai letters the file has stay its own.
     */
    private fun custom(context: Context?, id: String, thaiFontId: String): FontFamily? {
        val file: File = CustomFonts.fileFor(context, id) ?: return null
        if (!file.exists()) return null
        val thai = BundledFontFiles.byFamily[thaiFontId].orEmpty().map { it.resId to it.weight }
        // Keyed by the file too: a family must never point at another file of the same name.
        return cache.getOrPut("$id$FILE_SEPARATOR${file.path}$PARTNER_SEPARATOR$thaiFontId") {
            if (thai.isEmpty()) {
                FontFamily(Font(file, FontWeight.Normal))
            } else {
                FontFamily(IMPORTED_WEIGHTS.map { ImportedPairedFont(file, FontWeight(it), thai) })
            }
        }
    }

    /** Forgets cached families (after a custom font was deleted or replaced). */
    fun invalidate(id: String) {
        cache.remove(id)
        cache.keys.removeAll { it.startsWith("$id$FILE_SEPARATOR") }
        ImportedTypefaceLoader.forget(id)
    }

    private const val FILE_SEPARATOR = "|file="
    private const val PARTNER_SEPARATOR = "|thai="

    /** Weights an imported family offers (the usual UI weights; others resolve to the nearest). */
    private val IMPORTED_WEIGHTS = listOf(300, 400, 500, 600, 700)

    /**
     * A bundled Latin font plus its Thai partner as per-glyph fallback, loaded synchronously like a
     * resource font.
     */
    private class PairedFont(
        val resId: Int,
        override val weight: FontWeight,
        val partner: List<Pair<Int, Int>>,
    ) : AndroidFont(FontLoadingStrategy.Blocking, PairedTypefaceLoader, FontVariation.Settings()) {
        override val style: FontStyle = FontStyle.Normal

        override fun equals(other: Any?): Boolean =
            other is PairedFont && other.resId == resId && other.weight == weight && other.partner == partner

        override fun hashCode(): Int = (resId * 31 + weight.hashCode()) * 31 + partner.hashCode()

        override fun toString(): String = "PairedFont(resId=$resId, weight=$weight)"
    }

    /**
     * An imported font file plus a bundled Thai family ([thai]: resource id to weight) as
     * per-glyph fallback, asked for at [weight].
     */
    private class ImportedPairedFont(
        val file: File,
        override val weight: FontWeight,
        val thai: List<Pair<Int, Int>>,
    ) : AndroidFont(FontLoadingStrategy.Blocking, ImportedTypefaceLoader, FontVariation.Settings()) {
        override val style: FontStyle = FontStyle.Normal

        override fun equals(other: Any?): Boolean =
            other is ImportedPairedFont && other.file == file && other.weight == weight && other.thai == thai

        override fun hashCode(): Int = (file.hashCode() * 31 + weight.hashCode()) * 31 + thai.hashCode()

        override fun toString(): String = "ImportedPairedFont(file=${file.name}, weight=$weight)"
    }

    private object ImportedTypefaceLoader : AndroidFont.TypefaceLoader {
        private data class Key(val path: String, val modified: Long, val weight: Int, val thai: List<Pair<Int, Int>>)

        private val typefaces = ConcurrentHashMap<Key, Typeface>()

        fun forget(id: String) {
            val name = CustomFonts.fileNameOf(id) ?: return
            typefaces.keys.removeAll { File(it.path).name == name }
        }

        override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
            val imported = font as? ImportedPairedFont ?: return null
            val key = Key(imported.file.path, imported.file.lastModified(), imported.weight.weight, imported.thai)
            typefaces[key]?.let { return it }
            return try {
                build(context.resources, imported).also { typefaces[key] = it }
            } catch (e: Exception) {
                // The font alone (Thai from the system font) rather than no font at all.
                Log.w(TAG, "Could not pair an imported font with its Thai font", e)
                runCatching { Typeface.Builder(imported.file).build() }.getOrNull()
            }
        }

        override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? =
            loadBlocking(context, font)

        private fun build(res: Resources, font: ImportedPairedFont): Typeface {
            // The file's own weight and slant (OS/2 table); the requested weight is the style below.
            val own = PlatformFontFamily.Builder(PlatformFont.Builder(font.file).build()).build()
            var thai: PlatformFontFamily.Builder? = null
            for ((resId, weight) in font.thai) {
                val f = PlatformFont.Builder(res, resId).setWeight(weight).build()
                thai = thai?.apply { addFont(f) } ?: PlatformFontFamily.Builder(f)
            }
            return Typeface.CustomFallbackBuilder(own)
                .apply { thai?.let { addCustomFallback(it.build()) } }
                .setSystemFallback("sans-serif")
                .setStyle(PlatformFontStyle(font.weight.weight, PlatformFontStyle.FONT_SLANT_UPRIGHT))
                .build()
        }
    }

    private object PairedTypefaceLoader : AndroidFont.TypefaceLoader {
        private val typefaces = ConcurrentHashMap<Pair<Int, Int>, Typeface>()

        override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
            val paired = font as? PairedFont ?: return null
            val key = paired.resId to paired.weight.weight
            typefaces[key]?.let { return it }
            return try {
                build(context.resources, paired).also { typefaces[key] = it }
            } catch (e: Exception) {
                // Fall back to the plain Latin font (system Thai fallback) rather than failing.
                Log.w(TAG, "Could not build paired typeface", e)
                runCatching { context.resources.getFont(paired.resId) }.getOrNull()
            }
        }

        override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? =
            loadBlocking(context, font)

        private fun build(res: Resources, font: PairedFont): Typeface {
            val latin = PlatformFontFamily.Builder(
                PlatformFont.Builder(res, font.resId).setWeight(font.weight.weight).build(),
            ).build()
            var thai: PlatformFontFamily.Builder? = null
            for ((resId, weight) in font.partner) {
                val f = PlatformFont.Builder(res, resId).setWeight(weight).build()
                thai = thai?.apply { addFont(f) } ?: PlatformFontFamily.Builder(f)
            }
            return Typeface.CustomFallbackBuilder(latin)
                .apply { thai?.let { addCustomFallback(it.build()) } }
                .setSystemFallback("sans-serif")
                .setStyle(PlatformFontStyle(font.weight.weight, PlatformFontStyle.FONT_SLANT_UPRIGHT))
                .build()
        }
    }
}
