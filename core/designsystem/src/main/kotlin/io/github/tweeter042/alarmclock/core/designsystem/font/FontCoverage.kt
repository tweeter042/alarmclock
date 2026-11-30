package io.github.tweeter042.alarmclock.core.designsystem.font

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Which characters a font file itself contains, read from its `cmap` table (TrueType and
 * OpenType/CFF files; not collections). Android's own checks (`Paint.hasGlyph`) also count the
 * system fallback fonts, which always cover Thai, so they cannot tell a Latin-only font apart.
 */
internal object FontCoverage {

    /** Thai letters every Thai text needs: consonants, a vowel and a tone mark (ก ม า ่). */
    private val THAI_PROBE = intArrayOf(0x0E01, 0x0E21, 0x0E32, 0x0E48)

    /** True if [file] has Thai letters, false if not, null if it cannot be read as a font. */
    fun supportsThai(file: File): Boolean? = mapsAll(file, THAI_PROBE)

    /** True if [file] maps every code point of [codePoints]; null if it is not a readable font. */
    fun mapsAll(file: File, codePoints: IntArray): Boolean? = try {
        RandomAccessFile(file, "r").use { font -> CharacterMap.read(font)?.let { map -> codePoints.all(map::maps) } }
    } catch (e: IOException) {
        null
    } catch (e: RuntimeException) {
        // Truncated or malformed tables (offsets past the end, negative lengths).
        null
    }

    /** A Unicode character map: one subtable of format 4 (BMP) or 12 (full Unicode). */
    private class CharacterMap(private val table: ByteBuffer, private val format: Int) {

        fun maps(codePoint: Int): Boolean = when (format) {
            4 -> format4Glyph(codePoint) != 0
            else -> format12Glyph(codePoint) != 0L
        }

        private fun u16(at: Int): Int = table.getShort(at).toInt() and 0xFFFF

        private fun u32(at: Int): Long = table.getInt(at).toLong() and 0xFFFFFFFFL

        /** Segment mapping to delta values (the usual table for the Basic Multilingual Plane). */
        private fun format4Glyph(c: Int): Int {
            if (c > 0xFFFF) return 0
            val segX2 = u16(6)
            val endCodes = 14
            val startCodes = endCodes + segX2 + 2
            val idDeltas = startCodes + segX2
            val idRangeOffsets = idDeltas + segX2
            for (i in 0 until segX2 / 2) {
                if (u16(endCodes + 2 * i) < c) continue
                val start = u16(startCodes + 2 * i)
                if (start > c) return 0
                val delta = u16(idDeltas + 2 * i)
                val rangeOffsetAt = idRangeOffsets + 2 * i
                val rangeOffset = u16(rangeOffsetAt)
                if (rangeOffset == 0) return (c + delta) and 0xFFFF
                val glyph = u16(rangeOffsetAt + rangeOffset + 2 * (c - start))
                return if (glyph == 0) 0 else (glyph + delta) and 0xFFFF
            }
            return 0
        }

        /** Segmented coverage (groups of consecutive characters), for fonts beyond the BMP. */
        private fun format12Glyph(c: Int): Long {
            val groups = u32(12)
            for (i in 0 until groups) {
                val at = 16 + 12 * i.toInt()
                val start = u32(at)
                if (c < start) return 0
                if (c <= u32(at + 4)) return u32(at + 8) + (c - start)
            }
            return 0
        }

        companion object {
            private const val TRUE_TYPE = 0x00010000L
            private const val APPLE_TRUE_TYPE = 0x74727565L // "true"
            private const val OPEN_TYPE_CFF = 0x4F54544FL // "OTTO"
            private const val CMAP = 0x636D6170L // "cmap"

            /** Preferred Unicode subtables (platform, encoding): full repertoire first. */
            private val PREFERENCE = listOf(3 to 10, 0 to 4, 0 to 6, 3 to 1, 0 to 3, 0 to 2, 0 to 1, 0 to 0)

            fun read(font: RandomAccessFile): CharacterMap? {
                val version = font.u32(0)
                if (version != TRUE_TYPE && version != APPLE_TRUE_TYPE && version != OPEN_TYPE_CFF) return null
                val tables = font.u16(4)
                val cmap = (0 until tables).map { 12L + 16 * it }.firstOrNull { font.u32(it) == CMAP }?.let { font.u32(it + 8) }
                    ?: return null
                val subtables = (0 until font.u16(cmap + 2)).map { i ->
                    val record = cmap + 4 + 8 * i
                    Triple(font.u16(record), font.u16(record + 2), cmap + font.u32(record + 4))
                }
                val candidates = PREFERENCE.mapNotNull { (platform, encoding) ->
                    subtables.firstOrNull { it.first == platform && it.second == encoding }?.third
                }
                for (offset in candidates) {
                    when (font.u16(offset)) {
                        4 -> return CharacterMap(font.bytes(offset, font.u16(offset + 2).toLong()), 4)
                        12 -> return CharacterMap(font.bytes(offset, font.u32(offset + 4)), 12)
                    }
                }
                return null
            }

            private fun RandomAccessFile.u16(at: Long): Int {
                seek(at)
                return readUnsignedShort()
            }

            private fun RandomAccessFile.u32(at: Long): Long {
                seek(at)
                return readInt().toLong() and 0xFFFFFFFFL
            }

            private fun RandomAccessFile.bytes(at: Long, length: Long): ByteBuffer {
                // A cmap subtable is at most a few hundred kB (full-Unicode CJK fonts).
                if (length < 16 || length > MAX_SUBTABLE_BYTES || at + length > length()) throw IOException("Bad cmap subtable")
                val bytes = ByteArray(length.toInt())
                seek(at)
                readFully(bytes)
                return ByteBuffer.wrap(bytes)
            }

            private const val MAX_SUBTABLE_BYTES = 4L * 1024 * 1024
        }
    }
}
