package org.pawtrace.core.mapui.style

import java.io.File

/**
 * Where MapLibre finds the letters of each alphabet (ADR-002). A tile with a letter that is nowhere is not drawn
 * at all, so every character has a place:
 *
 * - In the app: Latin, Greek, Cyrillic, Hebrew and Arabic, in the format of MapLibre.
 * - MapLibre itself draws those of Chinese, Japanese and Korean with the font of the phone.
 * - Most of the rest are in the [phone] too, one file for each alphabet.
 * - What no font has is blank.
 *
 * @param phone the folder with the fonts of Android.
 */
internal class MapFonts(
    private val phone: File = File("/system/fonts"),
) {
    /** For the property `font-faces` of a style. The first font with a character wins. */
    fun faces(): Map<String, Any> {
        val names = phone.list().orEmpty().toSet()
        val ofPhone =
            ALPHABETS.mapNotNull { (alphabet, characters) ->
                FILES
                    .map { it.format(alphabet) }
                    .find { it in names }
                    ?.let { face("file://${File(phone, it).path}", characters) }
            }
        return mapOf(NAME to ofPhone + face("asset://fonts/blank.ttf", *rest().toTypedArray()))
    }

    private fun face(
        url: String,
        vararg characters: IntRange,
    ) = mapOf(
        "url" to url,
        "unicode-range" to characters.map { "U+%04X-%04X".format(it.first, it.last) },
    )

    /** What is neither in the app nor in MapLibre, in groups as long as possible. */
    private fun rest(): List<IntRange> {
        val known = (BUNDLED + BY_MAPLIBRE).sortedBy { it.first }
        val starts = listOf(0) + known.map { it.last + 1 }
        val ends = known.map { it.first - 1 } + LAST
        return starts.zip(ends) { start, end -> start..end }.filterNot(IntRange::isEmpty)
    }

    companion object {
        /** A folder in `assets/glyphs`. */
        const val NAME = "Noto Sans Medium"
        const val GLYPHS = "asset://glyphs/{fontstack}/{range}.pbf"

        /** The files in that folder. */
        val BUNDLED =
            listOf(0x0000..0x06FF, 0x1E00..0x21FF, 0xFB00..0xFBFF, 0xFE00..0xFEFF)
        private val BY_MAPLIBRE = listOf(0x3000..0x30FF, 0x4E00..0x9FFF, 0xAC00..0xD7FF)

        /** MapLibre only knows the characters of 16 bits. */
        private const val LAST = 0xFFFF

        /**
         * Those that MapLibre writes well: from left to right. The names are those of the Noto fonts, which
         * Android brings.
         */
        private val ALPHABETS =
            mapOf(
                "Devanagari" to 0x0900..0x097F,
                "Bengali" to 0x0980..0x09FF,
                "Gurmukhi" to 0x0A00..0x0A7F,
                "Gujarati" to 0x0A80..0x0AFF,
                "Oriya" to 0x0B00..0x0B7F,
                "Tamil" to 0x0B80..0x0BFF,
                "Telugu" to 0x0C00..0x0C7F,
                "Kannada" to 0x0C80..0x0CFF,
                "Malayalam" to 0x0D00..0x0D7F,
                "Sinhala" to 0x0D80..0x0DFF,
                "Thai" to 0x0E00..0x0E7F,
                "Lao" to 0x0E80..0x0EFF,
                "Tibetan" to 0x0F00..0x0FFF,
                "Myanmar" to 0x1000..0x109F,
                "Georgian" to 0x10A0..0x10FF,
                "Ethiopic" to 0x1200..0x139F,
                "CanadianAboriginal" to 0x1400..0x167F,
                "Khmer" to 0x1780..0x17FF,
                "Tifinagh" to 0x2D30..0x2D7F,
            )

        /** The name of the file depends on the version of Android. */
        private val FILES =
            listOf("Sans", "Serif").flatMap { style ->
                listOf("Regular.ttf", "Regular.otf", "VF.ttf").map { "Noto$style%s-$it" }
            }
    }
}
