package io.github.tweeter042.alarmclock.core.model.theme

import kotlinx.serialization.Serializable
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/** The colours a user picks for one mode (light or dark) of their palette, as ARGB. */
@Serializable
data class PaletteKeyColors(
    /** The page. */
    val background: Long,
    /** Text and icons on the page. */
    val text: Long,
    /** The main colour: buttons, switches, selection (Terminal: the phosphor of everything). */
    val primary: Long,
    /** The second colour: highlights, badges, the seconds hand. */
    val accent: Long,
)

/** One key colour of [PaletteKeyColors]. */
enum class PaletteKey { BACKGROUND, TEXT, PRIMARY, ACCENT }

/** The value of [key] in these colours. */
fun PaletteKeyColors.get(key: PaletteKey): Long = when (key) {
    PaletteKey.BACKGROUND -> background
    PaletteKey.TEXT -> text
    PaletteKey.PRIMARY -> primary
    PaletteKey.ACCENT -> accent
}

/** These colours with [key] set to [color]. */
fun PaletteKeyColors.with(key: PaletteKey, color: Long): PaletteKeyColors = when (key) {
    PaletteKey.BACKGROUND -> copy(background = color)
    PaletteKey.TEXT -> copy(text = color)
    PaletteKey.PRIMARY -> copy(primary = color)
    PaletteKey.ACCENT -> copy(accent = color)
}

/**
 * A palette the user made for one theme (Settings › Appearance › Create palette): a name and a few
 * key colours for light and dark; the theme's own palette builder derives the other roles
 * ([CustomPalettes.spec]), so the design language stays intact.
 *
 * Its [id] carries the whole definition, so wherever a palette id is resolved
 * ([ThemeCatalog.palette]: the app, widgets, notifications, the watch, a single alarm's ring screen)
 * the palette works without the settings. Changing a palette changes its id; the settings that
 * pointed at the old id are moved to the new one when it is saved.
 */
@Serializable
data class CustomPalette(
    val themeId: ThemeId,
    val name: String,
    val light: PaletteKeyColors,
    val dark: PaletteKeyColors,
) {
    val id: String get() = CustomPalettes.idOf(this)
}

/** User palettes ([CustomPalette]): ids, the theme's key colours and the derived palette. */
object CustomPalettes {

    /** Prefix of every user palette id; built-in palette ids never contain ':'. */
    const val ID_PREFIX = "custom:"

    /** The longest name kept (the name is part of the id). */
    const val MAX_NAME_LENGTH = 40

    private val cache = object : LinkedHashMap<String, PaletteSpec>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PaletteSpec>?): Boolean = size > CACHE_SIZE
    }
    private const val CACHE_SIZE = 64

    fun isCustomId(paletteId: String?): Boolean = paletteId?.startsWith(ID_PREFIX) == true

    /** "custom:<THEME>:<light bg,text,primary,accent>:<dark …>:<url-encoded name>" (hex ARGB). */
    fun idOf(palette: CustomPalette): String {
        fun hex(k: PaletteKeyColors) = listOf(k.background, k.text, k.primary, k.accent)
            .joinToString("") { "%08X".format(Locale.ROOT, it and 0xFFFFFFFFL) }
        val name = URLEncoder.encode(palette.name.take(MAX_NAME_LENGTH), Charsets.UTF_8.name())
        return "$ID_PREFIX${palette.themeId.name}:${hex(palette.light)}:${hex(palette.dark)}:$name"
    }

    /** The palette behind a user palette id, or null for any other (or a damaged) id. */
    fun parse(paletteId: String?): CustomPalette? {
        if (!isCustomId(paletteId)) return null
        val parts = paletteId!!.removePrefix(ID_PREFIX).split(':', limit = 4)
        if (parts.size != 4) return null
        val themeId = ThemeId.entries.firstOrNull { it.name == parts[0] } ?: return null
        val light = keys(parts[1]) ?: return null
        val dark = keys(parts[2]) ?: return null
        val name = runCatching { URLDecoder.decode(parts[3], Charsets.UTF_8.name()) }.getOrNull() ?: return null
        return CustomPalette(themeId, name, light, dark)
    }

    private fun keys(hex: String): PaletteKeyColors? {
        if (hex.length != 32) return null
        val values = (0 until 4).map { hex.substring(it * 8, it * 8 + 8).toLongOrNull(16) ?: return null }
        return PaletteKeyColors(values[0], values[1], values[2], values[3])
    }

    /** The full palette of [palette] (cached): the theme's builder fed with its key colours. */
    fun spec(palette: CustomPalette): PaletteSpec {
        val id = palette.id
        synchronized(cache) { cache[id]?.let { return it } }
        val info = ThemeCatalog.theme(palette.themeId)
        val dark = ThemeDefinitions.fromKeys(palette.themeId, palette.dark, dark = true)
        // Dark-only themes have one set of colours.
        val light = if (info.supportsLight) ThemeDefinitions.fromKeys(palette.themeId, palette.light, dark = false) else dark
        val spec = PaletteSpec(id = id, nameEn = palette.name, nameTh = palette.name, light = light, dark = dark)
        synchronized(cache) { cache[id] = spec }
        return spec
    }

    /** The key colours [themeId] lets the user choose; the others are fixed by its design language. */
    fun keysFor(themeId: ThemeId): List<PaletteKey> = when (themeId) {
        // One phosphor colour is the text, the controls and the clock.
        ThemeId.TERMINAL -> listOf(PaletteKey.BACKGROUND, PaletteKey.PRIMARY, PaletteKey.ACCENT)
        // Pure black, light grey text and one colour.
        ThemeId.AMOLED -> listOf(PaletteKey.PRIMARY)
        else -> PaletteKey.entries
    }

    /** The key colours of a built-in palette (a starting point for a new palette). */
    fun keysOf(colors: PaletteColors): PaletteKeyColors =
        PaletteKeyColors(colors.background, colors.onBackground, colors.primary, colors.accent)

    /** A new palette for [themeId] that starts from its palette [basePaletteId] (built-in or user). */
    fun startFrom(themeId: ThemeId, basePaletteId: String?, name: String): CustomPalette {
        val base = ThemeCatalog.palette(themeId, basePaletteId)
        return CustomPalette(themeId, name.take(MAX_NAME_LENGTH), keysOf(base.light), keysOf(base.dark))
    }

    /** The user palettes of [themeId] in [palettes]. */
    fun of(themeId: ThemeId, palettes: List<CustomPalette>): List<CustomPalette> = palettes.filter { it.themeId == themeId }
}
