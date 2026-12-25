package org.pawtrace.core.domain.place

import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GeoJsonTest {
    private val a = LatLonE7(426_315_000, 6_577_000)
    private val b = LatLonE7(426_315_000, 6_600_001)
    private val c = LatLonE7(426_400_003, -5)
    private val hole = listOf(LatLonE7(426_320_000, 6_580_000), LatLonE7(426_320_000, 6_581_000), Samples.PLACE)

    private fun feature(
        geometry: String,
        properties: String = "null",
    ) = """{"type":"Feature","properties":$properties,"geometry":$geometry}"""

    private fun collection(vararg features: String) =
        """{"type":"FeatureCollection","features":[${features.joinToString()}]}"""

    private fun zonesOf(text: String) = ZoneFile.read(text).getOrNull()

    @Test
    fun `a shape comes back as it was`() {
        val circle = Geofence.Shape.Circle(a, 120.5)
        assertEquals("""{"type":"Point","coordinates":[0.6577,42.6315]}""", GeoJson.write(circle))
        assertEquals(circle, GeoJson.read(GeoJson.write(circle), 120.5))
        val polygon = Geofence.Shape.Polygon(listOf(a, b, c), listOf(hole))
        assertEquals(polygon, GeoJson.read(GeoJson.write(polygon)))
        assertNull(GeoJson.read("""{"type":"Point","coordinates":["x"]}""", 10.0))
        assertNull(GeoJson.read("{"))
    }

    @Test
    fun `a file can have many zones, and other things`() {
        val square = """{"type":"Polygon","coordinates":[[[0,0,900],[1,0,900],[1,1,900],[0,1,900],[0,0,900]]]}"""
        val two = """{"type":"MultiPolygon","coordinates":[[[[5,5],[6,5],[6,6],[5,5]]],[[[7,7],[8,7],[8,8],[7,7]]]]}"""
        val point = """{"type":"Point","coordinates":[1,2]}"""
        val mixed = """{"type":"GeometryCollection","geometries":[$point,$square]}"""
        val zones =
            zonesOf(
                collection(
                    feature(square, """{"NAME":" North meadow ","area":3}"""),
                    feature(point, """{"name":"Spring"}"""),
                    feature(two, """{"name":"","title":"Farm"}"""),
                    feature(mixed, """{"name":7}"""),
                    feature("null"),
                ),
            )
        assertEquals(listOf("North meadow", "Farm", "Farm", "7"), zones?.map { it.name })
        val corners =
            listOf(
                0.0 to 0.0,
                0.0 to 1.0,
                1.0 to 1.0,
                1.0 to 0.0,
            ).map { LatLonE7.ofDegrees(it.first, it.second) }
        assertEquals(corners, zones?.first()?.shape?.outer)
    }

    @Test
    fun `a file can be just a geometry`() {
        val zone = zonesOf("""{"type":"Polygon","coordinates":[[[0,0],[1,0],[1,1],[0,0]]]}""")?.single()
        assertNull(zone?.name)
        assertEquals(3, zone?.shape?.outer?.size)
    }

    @Test
    fun `what the app does not understand is said`() {
        val good = """{"type":"Polygon","coordinates":[[[0,0],[1,0],[1,1],[0,0]]]}"""
        val inMetres = """{"type":"Polygon","coordinates":[[[743000,4721000],[744000,4721000],[744000,4722000]]]}"""
        val flat = """{"type":"Polygon","coordinates":[[[0,0],[1,0],[0,0]]]}"""
        val badHole = """{"type":"Polygon","coordinates":[[[0,0],[1,0],[1,1],[0,0]],[[0,0]]]}"""
        listOf(
            "",
            "not json",
            "[]",
            "{}",
            collection(),
            feature("""{"type":"LineString","coordinates":[[0,0],[1,1]]}"""),
            feature("""{"type":"Polygon"}"""),
            feature("""{"type":"Polygon","coordinates":[]}"""),
            feature("""{"type":"Polygon","coordinates":[[["a","b"],[1],[2,2]]]}"""),
            feature(flat),
            feature(badHole),
            // One zone less than expected would be worse than none.
            collection(feature(good), feature(inMetres)),
        ).forEach { assertEquals(AppResult.Err(AppError.ZoneFileUnreadable), ZoneFile.read(it), it) }
    }
}
