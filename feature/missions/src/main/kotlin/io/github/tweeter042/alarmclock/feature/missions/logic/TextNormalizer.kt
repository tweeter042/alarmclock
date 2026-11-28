package io.github.tweeter042.alarmclock.feature.missions.logic

import java.text.Normalizer
import java.util.Locale

/**
 * Normalises typed or recognised text before it is compared with a target, so differences that
 * are invisible on screen never make a correct answer fail:
 *
 * - Unicode NFC (composed and decomposed accents compare equal);
 * - zero-width characters (ZWSP, ZWNJ, ZWJ, word joiner, BOM, soft hyphen) are removed — Thai
 *   keyboards and copied Thai text often contain them;
 * - Thai SARA AM written as NIKHAHIT + SARA AA (two code points) becomes the single SARA AM;
 * - Thai combining marks typed in a different order (tone mark before the vowel: ท + ่ + ี) are
 *   put in the usual order (vowel, then tone mark, then other signs);
 * - typographic apostrophes and quotes become ASCII;
 * - any run of whitespace (including no-break spaces) becomes one space; leading and trailing
 *   whitespace is dropped;
 * - letters are lower-cased (Thai has no case).
 */
object TextNormalizer {

    private val zeroWidth = setOf('\u200B', '\u200C', '\u200D', '\u2060', '\uFEFF', '\u00AD')

    fun normalize(text: String): String {
        val composed = Normalizer.normalize(text, Normalizer.Form.NFC)
        val cleaned = StringBuilder(composed.length)
        for (ch in composed) {
            when {
                ch in zeroWidth -> Unit
                ch == '\u2019' || ch == '\u2018' || ch == '\u02BC' -> cleaned.append('\'')
                ch == '\u201C' || ch == '\u201D' -> cleaned.append('"')
                else -> cleaned.append(ch)
            }
        }
        val thai = ThaiText.canonical(cleaned.toString())
        return collapseWhitespace(thai).lowercase(Locale.ROOT)
    }

    /** True when [typed] equals [target] after [normalize]. */
    fun matches(typed: String, target: String): Boolean = normalize(typed) == normalize(target)

    /**
     * How many characters at the start of the normalised [target] the normalised [typed] text
     * already matches (for "typed so far" highlighting).
     */
    fun correctPrefixLength(typed: String, target: String): Int {
        val a = normalize(typed)
        val b = normalize(target)
        var i = 0
        while (i < a.length && i < b.length && a[i] == b[i]) i++
        return i
    }

    /** True if [typed] (normalised) is a prefix of [target] (normalised): no typo so far. */
    fun isOnTrack(typed: String, target: String): Boolean = normalize(target).startsWith(normalize(typed))

    private fun collapseWhitespace(text: String): String {
        val out = StringBuilder(text.length)
        var pendingSpace = false
        for (ch in text) {
            if (ch.isWhitespace() || ch == '\u00A0' || ch == '\u2007' || ch == '\u202F') {
                pendingSpace = out.isNotEmpty()
            } else {
                if (pendingSpace) out.append(' ')
                pendingSpace = false
                out.append(ch)
            }
        }
        return out.toString()
    }
}

/** Thai-specific clean-up used by [TextNormalizer]. */
internal object ThaiText {
    private const val NIKHAHIT = '\u0E4D'
    private const val SARA_AA = '\u0E32'
    private const val SARA_AM = '\u0E33'

    /** Thai combining marks that sit above or below a consonant. */
    fun isMark(ch: Char): Boolean = ch == '\u0E31' || ch in '\u0E34'..'\u0E3A' || ch in '\u0E47'..'\u0E4E'

    /** Sort key of a mark: vowels first, then tone marks, then the remaining signs. */
    private fun markOrder(ch: Char): Int = when (ch) {
        in '\u0E48'..'\u0E4B' -> 1
        in '\u0E4C'..'\u0E4E' -> 2
        else -> 0
    }

    fun canonical(text: String): String {
        if (text.none { it in '\u0E00'..'\u0E7F' }) return text
        // NIKHAHIT (+ tone mark) + SARA AA → (tone mark +) SARA AM.
        val am = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == NIKHAHIT) {
                var j = i + 1
                val tones = StringBuilder()
                while (j < text.length && text[j] in '\u0E48'..'\u0E4B') {
                    tones.append(text[j]); j++
                }
                if (j < text.length && text[j] == SARA_AA) {
                    am.append(tones).append(SARA_AM)
                    i = j + 1
                    continue
                }
            }
            am.append(ch)
            i++
        }
        // Stable-sort each run of marks.
        val out = StringBuilder(am.length)
        var k = 0
        while (k < am.length) {
            if (!isMark(am[k])) {
                out.append(am[k]); k++; continue
            }
            var end = k
            while (end < am.length && isMark(am[end])) end++
            am.substring(k, end).toList().sortedBy(::markOrder).forEach(out::append)
            k = end
        }
        return out.toString()
    }
}
