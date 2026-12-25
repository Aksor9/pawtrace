package org.pawtrace.core.mapui.style

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.model.MapSourceKind
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class StyleComposerTest {
    private val maps =
        listOf(
            region("image", MapSourceKind.RASTER),
            region("relief", MapSourceKind.ELEVATION),
            region("base"),
            region("other").let { it.copy(look = it.look.copy(styleFamily = "unknown")) },
        )
    private val text = StyleComposer.compose(sampleColors, maps)
    private val style = Json.parseToJsonElement(text).jsonObject
    private val layers = style.getValue("layers").jsonArray.map { it.jsonObject }
    private val assets = ApplicationProvider.getApplicationContext<Context>().assets

    private fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.content

    @Test
    fun `it does not refer to anything on the internet`() = assertFalse(Regex("https?://").containsMatchIn(text))

    @Test
    fun `every layer has its own name and an existing source`() {
        val ids = layers.map { it.text("id") }
        assertEquals(ids.distinct(), ids)
        val sources = style.getValue("sources").jsonObject.keys
        assertTrue(layers.mapNotNull { it.text("source") }.all { it in sources })
    }

    @Test
    fun `every font is in the app`() {
        val fonts =
            layers
                .mapNotNull { it["layout"]?.jsonObject?.get("text-font") }
                .flatMap { it.jsonArray }
                .map { it.jsonPrimitive.content }
                .toSet()
        assertEquals(setOf(MapFonts.NAME), fonts)
        val template = style.text("glyphs").orEmpty().removePrefix("asset://")
        for (first in MapFonts.BUNDLED.flatMap { it.step(256) }) {
            val path = template.replace("{fontstack}", MapFonts.NAME).replace("{range}", "$first-${first + 255}")
            assets.open(path).use { assertTrue(it.read() >= 0, path) }
        }
        assets.open("fonts/blank.ttf").use { assertTrue(it.read() >= 0) }
    }

    @Test
    fun `each map is a file of the phone`() {
        val sources = style.getValue("sources").jsonObject
        val base = sources.getValue("map-base").jsonObject
        assertEquals("vector", base.text("type"))
        assertEquals("pmtiles://file:///maps/base.pmtiles", base.text("url"))
        assertEquals("terrarium", sources.getValue("map-relief").jsonObject.text("encoding"))
        assertEquals("raster", sources.getValue("map-image").jsonObject.text("type"))
        assertTrue(layers.none { it.text("source") == "map-other" }, "Nobody knows how to draw it")
    }

    @Test
    fun `the zones go over the maps, and under the animals and their tracks`() {
        val order = layers.map { it.text("id") }
        val expected =
            listOf("map-image-image", "zones-area", "zones-edge", "tracks-line", "places", "user", "subjects-markers")
        assertEquals(expected, order.filter { it in expected })
    }

    @Test
    fun `only the gaps are dashed`() {
        val lines = layers.filter { it.text("source") == "tracks" }.associateBy { it.text("id") }
        val dashed = lines.filterValues { it["paint"]?.jsonObject?.containsKey("line-dasharray") == true }
        assertEquals(setOf("tracks-gaps"), dashed.keys)
        assertEquals(
            """["has","gap"]""",
            dashed.values
                .single()
                .getValue("filter")
                .toString(),
        )
        assertEquals("""["!",["has","gap"]]""", lines.getValue("tracks-line").getValue("filter").toString())
    }

    @Test
    fun `the relief goes under the names, and the animals over everything`() {
        val order = layers.map { it.text("id") }
        val expected = listOf("grid-lines", "map-base-land", "map-relief-relief", "map-base-towns", "map-image-image")
        val found = order.filter { it in expected || it == "tracks-line" }
        assertEquals(expected + "tracks-line", found)
    }

    @Test
    fun `the names are in the language of the app`() {
        val spanish = StyleComposer.compose(sampleColors, maps, Reading(language = "es"))
        assertTrue(""""name:es"""" in spanish)
        assertFalse(""""name:es"""" in text)
    }

    /** Without its picture, a place would keep the tile from being drawn. */
    @Test
    fun `every place has a picture`() {
        val places = layers.single { it.text("id") == "map-base-places" }.getValue("layout").toString()
        PlaceIcon.entries.forEach { assertTrue("\"${it.id}\"" in places) }
        val kinds = PlaceIcon.entries.flatMap { it.kinds }
        assertEquals(kinds.distinct(), kinds)
    }

    @Test
    fun `the age is never hidden to make room`() {
        val markers = layers.filter { it.text("id") in MapLayers.Markers }
        assertEquals(MapLayers.Markers.size, markers.size)
        markers.map { it.getValue("layout").jsonObject }.forEach { layout ->
            assertEquals("true", layout.text("text-allow-overlap"))
            assertEquals("""["get","age"]""", layout.getValue("text-field").toString())
        }
    }

    /** MapLibre hides a name that touches the age, and that would be all of them. */
    @Test
    fun `there is room for the name under the age`() {
        val layouts = layers.associate { it.text("id") to it["layout"]?.jsonObject }
        val age = layouts.getValue("subjects-markers")!!
        val name = layouts.getValue("subjects-names")!!
        val number = { layout: JsonObject, key: String -> layout.getValue(key).jsonPrimitive.float }
        val top = { layout: JsonObject, key: String ->
            layout
                .getValue(key)
                .jsonArray[1]
                .jsonPrimitive.float
        }
        val size = number(age, "text-size")
        val bottomOfAge =
            (top(age, "text-offset") + number(age, "text-line-height")) * size + number(age, "text-padding")
        assertTrue(top(name, "icon-offset") - number(name, "icon-padding") >= bottomOfAge + 2)
    }

    @Test
    fun `texts grow with the font of the phone`() {
        fun ageSize(fontScale: Float): Float {
            val layers =
                Json
                    .parseToJsonElement(
                        StyleComposer.compose(sampleColors, reading = Reading(fontScale = fontScale)),
                    ).jsonObject
                    .getValue("layers")
            val markers = layers.jsonArray.map { it.jsonObject }.first { it.text("id") in MapLayers.Markers }
            return markers
                .getValue("layout")
                .jsonObject
                .getValue("text-size")
                .jsonPrimitive.float
        }
        assertEquals(ageSize(1f) * 2, ageSize(2f))
    }

    @Test
    fun `it has the colours of the theme`() {
        val paint = layers.first().getValue("paint").jsonObject
        assertEquals("#102030", paint.text("background-color"))
    }
}
