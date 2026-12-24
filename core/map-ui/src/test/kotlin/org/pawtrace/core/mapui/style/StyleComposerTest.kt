package org.pawtrace.core.mapui.style

import android.content.Context
import androidx.compose.ui.graphics.Color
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
import org.pawtrace.core.mapui.MapColors
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class StyleComposerTest {
    private val colors =
        MapColors(
            background = Color(0xFF102030),
            grid = Color.Gray,
            ink = Color.White,
            muted = Color.LightGray,
            alert = Color.Red,
        )
    private val text = StyleComposer.compose(colors)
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
    fun `every font is in the app, with three alphabets`() {
        val fonts =
            layers
                .mapNotNull { it["layout"]?.jsonObject?.get("text-font") }
                .flatMap { it.jsonArray }
                .map { it.jsonPrimitive.content }
                .toSet()
        assertTrue(fonts.isNotEmpty())
        // Luna in Latin, Λούνα in Greek and Луна in Cyrillic.
        val ranges = listOf("Luna", "Λούνα", "Луна").flatMap { it.toList() }.map { it.code / 256 * 256 }.toSet()
        val template = style.text("glyphs").orEmpty().removePrefix("asset://")
        for (font in fonts) {
            for (first in ranges) {
                val path = template.replace("{fontstack}", font).replace("{range}", "$first-${first + 255}")
                assets.open(path).use { assertTrue(it.read() >= 0, path) }
            }
        }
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
            val layers = Json.parseToJsonElement(StyleComposer.compose(colors, fontScale)).jsonObject.getValue("layers")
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
