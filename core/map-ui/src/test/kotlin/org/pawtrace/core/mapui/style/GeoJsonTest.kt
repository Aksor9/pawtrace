package org.pawtrace.core.mapui.style

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.content.SubjectMarker
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.mapui.content.UserMarker
import org.pawtrace.core.mapui.grid.GridLine
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GeoJsonTest {
    private val here = LatLonE7.ofDegrees(42.70, 0.85)
    private val there = LatLonE7.ofDegrees(42.69, 0.87)

    private fun features(json: String): List<JsonObject> =
        Json
            .parseToJsonElement(json)
            .jsonObject
            .getValue("features")
            .jsonArray
            .map { it.jsonObject }

    private val JsonObject.coordinates: JsonArray
        get() = getValue("geometry").jsonObject.getValue("coordinates").jsonArray

    private fun JsonObject.property(name: String) = getValue("properties").jsonObject[name]?.jsonPrimitive?.content

    @Test
    fun `an animal takes its age, its state and its pictures to the map`() {
        val luna =
            SubjectMarker(
                id = SubjectId("luna"),
                name = "Luna",
                iconKey = "paw",
                color = Color.Red,
                position = here,
                freshness = Freshness.STALE,
                age = "8 min ago",
            )
        val feature = features(GeoJson.subjects(listOf(luna))).single()
        assertEquals(listOf(0.85, 42.70), feature.coordinates.map { it.jsonPrimitive.double })
        assertEquals("luna", feature.property("id"))
        assertEquals("8 min ago", feature.property("age"))
        assertEquals("name/Luna", feature.property("name"))
        assertEquals("subject/${0xFFFF0000.toInt()}/paw/L/STALE/false", feature.property("image"))
        assertEquals(Freshness.STALE.severity.toString(), feature.property("severity"))
    }

    @Test
    fun `a name can have any character`() {
        val name = """"Luna" \ 🐕"""
        val marker =
            SubjectMarker(SubjectId("a"), name, "initial", Color.Red, here, Freshness.LIVE, "1 s ago")
        assertEquals("name/$name", features(GeoJson.subjects(listOf(marker))).single().property("name"))
    }

    @Test
    fun `a track needs two points`() {
        val tracks = listOf(TrackLine(Color.Blue, listOf(here)), TrackLine(Color.Green, listOf(here, there)))
        val feature = features(GeoJson.tracks(tracks)).single()
        assertEquals("#00FF00", feature.property("color"))
        assertEquals(2, feature.coordinates.size)
    }

    @Test
    fun `the circle of the error is closed and has its radius`() {
        val ring =
            features(
                GeoJson.uncertainty(listOf(ErrorCircle(here, 50.0, Color.Red), ErrorCircle(there, 0.0, Color.Red))),
            ).single()
                .coordinates
                .single()
                .jsonArray
                .map { it.jsonArray.map { number -> number.jsonPrimitive.double } }
        assertEquals(ring.first(), ring.last())
        ring.forEach { (longitude, latitude) ->
            assertEquals(50.0, Geodesy.distanceM(here, LatLonE7.ofDegrees(latitude, longitude)), 0.05)
        }
    }

    @Test
    fun `the user has a beam only if the compass works`() {
        val lost = features(GeoJson.user(UserMarker(here))).single()
        val oriented = features(GeoJson.user(UserMarker(here, headingDeg = 120.0))).single()
        assertEquals("user/false", lost.property("image"))
        assertEquals("user/true", oriented.property("image"))
        assertEquals("120.0", oriented.property("heading"))
        assertTrue(features(GeoJson.user(null)).isEmpty())
    }

    @Test
    fun `only the lines of a kilometre have a label`() {
        val lines =
            listOf(
                GridLine(listOf(here, there), label = "742", isMain = true),
                GridLine(listOf(here, there), label = null, isMain = false),
            )
        val (kilometre, other) = features(GeoJson.grid(lines))
        assertEquals("742", kilometre.property("label"))
        assertEquals("true", kilometre.property("main"))
        assertFalse("label" in other.getValue("properties").jsonObject)
    }

    @Test
    fun `the worst state wins in a group`() {
        val order = Freshness.entries.sortedBy { it.severity }
        assertEquals(Freshness.entries, order)
        assertEquals(order.size, order.map { it.severity }.distinct().size)
    }
}
