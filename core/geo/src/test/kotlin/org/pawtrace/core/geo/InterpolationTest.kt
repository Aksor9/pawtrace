package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InterpolationTest {
    private val start = LatLonE7.ofDegrees(42.6315, 0.6577)

    @Test
    fun `a part of a short way is on it`() {
        for (bearingDeg in 0..350 step 10) {
            val end = Geodesy.destination(start, bearingDeg.toDouble(), 1_000.0)
            val expected = Geodesy.destination(start, bearingDeg.toDouble(), 300.0)
            assertTrue(Geodesy.distanceM(expected, start.towards(end, part = 0.3)) < 0.03)
            assertEquals(start, start.towards(end, part = 0.0))
            assertEquals(end, start.towards(end, part = 1.0))
        }
        assertEquals(start, start.towards(start, part = 0.5))
        assertFailsWith<IllegalArgumentException> { start.towards(start, part = 1.1) }
    }

    @Test
    fun `a short way can cross the antimeridian`() {
        val west = LatLonE7.ofDegrees(10.0, 179.999)
        val east = LatLonE7.ofDegrees(10.0, -179.997)
        assertEquals(-179.998, west.towards(east, part = 0.75).longitude, 1e-7)
        assertEquals(179.9995, west.towards(east, part = 0.125).longitude, 1e-7)
    }
}
