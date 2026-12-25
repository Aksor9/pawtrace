package org.pawtrace.core.mapui.style

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MapFontsTest {
    @get:Rule
    val phone = TemporaryFolder()

    private class Face(
        val url: String,
        val characters: List<IntRange>,
    )

    private fun faces(): List<Face> =
        json(MapFonts(phone.root).faces().getValue(MapFonts.NAME)).jsonArray.map { face ->
            val ranges =
                face.jsonObject
                    .getValue("unicode-range")
                    .jsonArray
                    .map { it.jsonPrimitive.content }
            Face(
                url =
                    face.jsonObject
                        .getValue("url")
                        .jsonPrimitive.content,
                characters =
                    ranges.map { range ->
                        val (first, last) = range.removePrefix("U+").split("-").map { it.toInt(radix = 16) }
                        first..last
                    },
            )
        }

    @Test
    fun `it uses the fonts of the phone, whatever its version`() {
        listOf(
            "NotoSansThai-Regular.ttf",
            "NotoSansThaiUI-Regular.ttf",
            "NotoSerifThai-Regular.ttf",
            "NotoSansDevanagari-VF.ttf",
            "NotoSerifTibetan-VF.ttf",
            "Roboto-Regular.ttf",
        ).forEach { phone.newFile(it) }
        val ofPhone = faces().dropLast(1).associate { it.url to it.characters.single() }
        assertEquals(
            mapOf(
                "file://${phone.root}/NotoSansDevanagari-VF.ttf" to 0x0900..0x097F,
                "file://${phone.root}/NotoSansThai-Regular.ttf" to 0x0E00..0x0E7F,
                "file://${phone.root}/NotoSerifTibetan-VF.ttf" to 0x0F00..0x0FFF,
            ),
            ofPhone,
        )
    }

    /** A letter that is nowhere leaves a hole in the map (ADR-002). */
    @Test
    fun `what the phone does not have is blank`() {
        val blank = faces().single()
        assertEquals("asset://fonts/blank.ttf", blank.url)
        val ranges = blank.characters
        // Thai, a star, the two halves of an emoji and the last one.
        listOf(0x0E01, 0x2605, 0xD83D, 0xDC15, 0xFFFF).forEach { letter -> assertTrue(ranges.any { letter in it }) }
        // Those of the app and those that MapLibre draws are not.
        listOf('a', 'ñ', 'Λ', 'Л', 'ش', '→', 'ﻣ', '中', 'カ', '한').forEach { letter ->
            assertTrue(ranges.none { letter.code in it }, "$letter")
        }
    }
}
