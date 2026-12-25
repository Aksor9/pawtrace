package org.pawtrace.core.mapui.style

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.content.NodeMarker
import org.pawtrace.core.mapui.content.PlaceMarker
import org.pawtrace.core.mapui.content.ZoneArea
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7
import kotlin.test.assertEquals

class PlacesGeoJsonTest {
    private val south = LatLonE7.ofDegrees(42.60, 0.80)
    private val east = LatLonE7.ofDegrees(42.65, 0.90)
    private val north = LatLonE7.ofDegrees(42.70, 0.85)

    private fun features(json: String): List<JsonObject> =
        Json
            .parseToJsonElement(json)
            .jsonObject
            .getValue("features")
            .jsonArray
            .map { it.jsonObject }

    private val JsonObject.geometry get() = getValue("geometry").jsonObject
    private val JsonObject.type get() = geometry.getValue("type").jsonPrimitive.content
    private val JsonObject.coordinates get() = geometry.getValue("coordinates").jsonArray

    private fun JsonObject.property(name: String) = getValue("properties").jsonObject[name]?.jsonPrimitive?.content

    private fun JsonArray.position() = LatLonE7.ofDegrees(this[1].jsonPrimitive.double, this[0].jsonPrimitive.double)

    @Test
    fun `a zone has its area, and its name where it does not cover the animals`() {
        val hole = listOf(south, east, LatLonE7.ofDegrees(42.61, 0.81))
        val polygon = ZoneArea("Farm", Geofence.Shape.Polygon(listOf(south, east, north), listOf(hole)))
        val circle = ZoneArea("House", Geofence.Shape.Circle(south, radiusM = 300.0))
        val (farm, house, farmName, houseName) = features(PlacesGeoJson.zones(listOf(polygon, circle), emptyList()))
        assertEquals(
            listOf("Polygon", "Polygon", "Point", "Point"),
            listOf(farm, house, farmName, houseName).map { it.type },
        )
        assertEquals(2, farm.coordinates.size)
        val ring =
            farm.coordinates
                .first()
                .jsonArray
                .map { it.jsonArray.position() }
        assertEquals(listOf(south, east, north, south), ring)
        assertEquals("name/Farm", farmName.property("name"))
        assertEquals(north, farmName.coordinates.position())
        val points =
            house.coordinates
                .first()
                .jsonArray
                .map { it.jsonArray.position() }
        points.forEach { assertEquals(300.0, Geodesy.distanceM(south, it), 0.5) }
        assertEquals(300.0, Geodesy.distanceM(south, houseName.coordinates.position()), 0.5)
    }

    @Test
    fun `the corners of the zone that is being drawn are joined from the second one on`() {
        val one = features(PlacesGeoJson.zones(emptyList(), listOf(south)))
        assertEquals(listOf("Point"), one.map { it.type })
        assertEquals("true", one.single().property("corner"))
        val two = features(PlacesGeoJson.zones(emptyList(), listOf(south, east)))
        assertEquals(listOf("LineString", "Point", "Point"), two.map { it.type })
    }

    @Test
    fun `a marker takes its pictures, and a node its age`() {
        val car = features(PlacesGeoJson.places(listOf(PlaceMarker("Van", "car", south)))).single()
        assertEquals("place/car", car.property("image"))
        assertEquals("name/Van", car.property("name"))
        val node = features(PlacesGeoJson.nodes(listOf(NodeMarker("Hut", north, "3 min ago")))).single()
        assertEquals("3 min ago", node.property("age"))
        assertEquals("name/Hut", node.property("name"))
        assertEquals(north, node.coordinates.position())
    }
}
