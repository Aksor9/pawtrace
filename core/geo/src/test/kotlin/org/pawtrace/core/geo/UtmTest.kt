package org.pawtrace.core.geo

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.model.LatLonE7
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UtmTest {
    private class Vertex(
        val name: String,
        val position: LatLonE7,
        val expected: UtmCoordinate,
    )

    /**
     * Flinders Peak is a geodetic vertex of the GDA94 technical manual, and the CN Tower a common
     * textbook example. The rest were computed with PROJ 9 (`EPSG:326xx` and `327xx`).
     */
    private val vertices =
        listOf(
            vertex("Flinders Peak", -37.95103341666667, 144.42486788888888, 55, 'H', 273_741.297, 5_796_489.777),
            vertex("Buninyong", -37.65282113888889, 143.92649552777777, 54, 'H', 758_173.797, 5_828_674.340),
            vertex("CN Tower", 43.64256666666667, -79.3871388888889, 17, 'T', 630_084.311, 4_833_438.549),
            vertex("Aneto area", 42.6955, 0.8520, 31, 'T', 324_054.609, 4_729_238.466),
            vertex("Bergen, zone widened", 60.39299, 5.32415, 32, 'V', 297_477.307, 6_700_830.063),
            vertex("Longyearbyen, zone widened", 78.22334, 15.64689, 33, 'X', 514_738.533, 8_683_376.098),
            vertex("Just south of the equator", -0.0001, -78.5, 17, 'M', 778_276.317, 9_999_988.936),
            vertex("Edge of Svalbard", 83.9, 41.9, 37, 'X', 534_390.831, 9_317_795.753),
        )

    @TestFactory
    fun `reference vertices`(): List<DynamicTest> =
        vertices.map { vertex ->
            dynamicTest(vertex.name) {
                val actual = assertNotNull(Utm.fromLatLon(vertex.position))
                assertEquals(vertex.expected.zone, actual.zone)
                assertEquals(vertex.expected.band, actual.band)
                assertEquals(vertex.expected.easting, actual.easting, 0.02)
                assertEquals(vertex.expected.northing, actual.northing, 0.02)
            }
        }

    @Test
    fun `special zones of Norway and Svalbard`() {
        fun zone(
            latitude: Double,
            longitude: Double,
        ) = Utm.fromLatLon(LatLonE7.ofDegrees(latitude, longitude))?.zone
        assertEquals(31, zone(60.0, 2.9))
        assertEquals(32, zone(60.0, 3.0))
        assertEquals(31, zone(55.0, 3.0))
        assertEquals(
            listOf(31, 33, 33, 35, 35, 37, 37),
            listOf(8.9, 9.0, 20.9, 21.0, 32.9, 33.0, 41.9).map { zone(75.0, it) },
        )
        assertEquals(38, zone(75.0, 42.0))
        assertEquals(30, zone(75.0, -0.1))
        assertEquals(1, zone(0.0, 180.0))
        assertEquals(60, zone(0.0, 179.9))
    }

    @Test
    fun `there is no UTM near the poles`() {
        assertNull(Utm.fromLatLon(LatLonE7.ofDegrees(84.1, 0.0)))
        assertNull(Utm.fromLatLon(LatLonE7.ofDegrees(-80.1, 0.0)))
        assertNotNull(Utm.fromLatLon(LatLonE7.ofDegrees(84.0, 0.0)))
        assertFailsWith<IllegalArgumentException> { UtmCoordinate(61, 'T', 0.0, 0.0) }
        assertFailsWith<IllegalArgumentException> { UtmCoordinate(31, 'I', 0.0, 0.0) }
    }

    @Test
    fun `converting there and back returns the same place`() {
        val random = Random(7)
        repeat(2_000) {
            val start = random.position(maxLatitude = 79.9)
            val back = Utm.toLatLon(assertNotNull(Utm.fromLatLon(start)))
            assertEquals(0.0, Geodesy.distanceM(start, back), 0.02)
        }
    }

    private fun vertex(
        name: String,
        latitude: Double,
        longitude: Double,
        zone: Int,
        band: Char,
        easting: Double,
        northing: Double,
    ) = Vertex(
        name,
        LatLonE7.ofDegrees(latitude, longitude),
        UtmCoordinate(zone, band, easting, northing),
    )
}
