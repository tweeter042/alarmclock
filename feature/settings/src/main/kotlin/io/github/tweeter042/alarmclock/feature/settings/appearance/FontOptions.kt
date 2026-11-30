package io.github.tweeter042.alarmclock.feature.settings.appearance

import io.github.tweeter042.alarmclock.core.model.font.FontCatalog
import io.github.tweeter042.alarmclock.core.model.font.FontCategory
import io.github.tweeter042.alarmclock.core.model.font.FontIds
import io.github.tweeter042.alarmclock.core.model.font.FontInfo

/** Which font a picker chooses. */
enum class FontPurpose { BODY, CLOCK }

enum class FontOptionKind { THEME_DEFAULT, SYSTEM, BUNDLED, IMPORTED }

/**
 * A font the user imported (CustomFonts in core:designsystem). Without Thai letters
 * ([supportsThai] false) its Thai text is set in the theme's Thai font
 * (`FontFamilies.importedThaiFontId`).
 */
data class ImportedFont(val id: String, val displayName: String, val sizeBytes: Long = 0L, val supportsThai: Boolean = false)

/** One row of the font picker. */
data class FontOption(
    val id: String,
    val kind: FontOptionKind,
    /** Display name of bundled / imported fonts (theme and system rows are named by the UI). */
    val name: String?,
    val category: FontCategory?,
    /** The font itself contains Thai letters ("Thai supported" badge). */
    val supportsThai: Boolean,
)

/** Pure list building for the font pickers. */
object FontOptions {

    private fun eligible(info: FontInfo, purpose: FontPurpose): Boolean = when (purpose) {
        FontPurpose.BODY -> info.forBody
        FontPurpose.CLOCK -> info.forClock
    }

    /** Categories that have at least one font for [purpose], in catalog order. */
    fun categories(purpose: FontPurpose): List<FontCategory> =
        FontCategory.entries.filter { category -> FontCatalog.fonts.any { it.category == category && eligible(it, purpose) } }

    /**
     * The picker rows: the theme font and the system font first, then the catalog fonts for
     * [purpose] (sorted by name), then imported fonts. [category] null = all categories (imported
     * fonts have no category and only appear under "All"); [thaiOnly] keeps fonts with Thai letters
     * (imported ones too).
     */
    fun options(
        purpose: FontPurpose,
        imported: List<ImportedFont>,
        category: FontCategory? = null,
        thaiOnly: Boolean = false,
    ): List<FontOption> {
        val fixed = listOf(
            FontOption(FontIds.THEME_DEFAULT, FontOptionKind.THEME_DEFAULT, null, null, supportsThai = true),
            FontOption(FontIds.SYSTEM, FontOptionKind.SYSTEM, null, null, supportsThai = true),
        )
        val bundled = FontCatalog.fonts
            .filter { eligible(it, purpose) }
            .filter { category == null || it.category == category }
            .filter { !thaiOnly || it.supportsThai }
            .sortedBy { it.displayName.lowercase() }
            .map { FontOption(it.id, FontOptionKind.BUNDLED, it.displayName, it.category, it.supportsThai) }
        val custom = if (category == null) {
            imported.filter { !thaiOnly || it.supportsThai }
                .sortedBy { it.displayName.lowercase() }
                .map { FontOption(it.id, FontOptionKind.IMPORTED, it.displayName, null, it.supportsThai) }
        } else {
            emptyList()
        }
        return fixed + bundled + custom
    }

    /** What kind of id a settings value is. */
    fun kindOf(fontId: String): FontOptionKind = when {
        fontId == FontIds.THEME_DEFAULT -> FontOptionKind.THEME_DEFAULT
        fontId == FontIds.SYSTEM -> FontOptionKind.SYSTEM
        fontId.startsWith(FontIds.CUSTOM_PREFIX) -> FontOptionKind.IMPORTED
        else -> FontOptionKind.BUNDLED
    }
}
