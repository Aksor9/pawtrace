package org.pawtrace.core.geo

import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AreasTest {
    private fun BoundingBox.side(isNorth: Boolean) = if (isNorth) northEast.latitude else southWest.latitude

    @Test
    fun `a radius fits inside its rectangle, and touches its sides`() {
        listOf(0.0 to 0.0, 42.63 to 0.65, -54.8 to -68.3, 69.6 to 18.9).forEach { (latitude, longitude) ->
            val center = LatLonE7.ofDegrees(latitude, longitude)
            val box = boundsAround(center, RADIUS_M)
            (0..<360 step 5).map { Geodesy.destination(center, it.toDouble(), RADIUS_M) }.forEach {
                assertTrue(it.latitude in box.side(false) - TINY..box.side(true) + TINY, "$it in $box")
                assertTrue(it.longitude in box.west - TINY..box.east + TINY, "$it in $box")
            }
            val north = Geodesy.distanceM(center, LatLonE7.ofDegrees(box.side(true), longitude))
            assertEquals(RADIUS_M, north, 1.0)
            val east = Geodesy.distanceM(center, LatLonE7.ofDegrees(latitude, box.east))
            assertTrue(east in RADIUS_M - 1..RADIUS_M * 1.02, "$east")
        }
    }

    @Test
    fun `a place is in the area or out of it`() {
        val ordesa = boundsAround(LatLonE7.ofDegrees(42.63, 0.65), RADIUS_M)
        assertTrue(ordesa.southWest in ordesa && ordesa.northEast in ordesa)
        assertFalse(LatLonE7(ordesa.northEast.latE7 + 1, ordesa.northEast.lonE7) in ordesa)
        assertFalse(LatLonE7(ordesa.southWest.latE7, ordesa.southWest.lonE7 - 1) in ordesa)

        val fiji = boundsAround(LatLonE7.ofDegrees(-17.0, 179.99), RADIUS_M)
        assertTrue(LatLonE7.ofDegrees(-17.0, 179.999) in fiji && LatLonE7.ofDegrees(-17.0, -179.999) in fiji)
        assertFalse(LatLonE7.ofDegrees(-17.0, 0.0) in fiji)
    }

    @Test
    fun `the size of an area`() {
        val fiji = boundsAround(LatLonE7.ofDegrees(-17.0, 179.99), RADIUS_M)
        assertTrue(fiji.crossesAntimeridian)
        listOf(fiji, boundsAround(LatLonE7.ofDegrees(42.63, 0.65), RADIUS_M)).forEach {
            assertEquals(2 * RADIUS_M, it.heightM, 1.0)
            assertEquals(2 * RADIUS_M, it.widthM, 0.02 * RADIUS_M)
        }
        assertEquals(40_075_017.0, BoundingBox.WORLD.widthM, 100.0)
    }

    @Test
    fun `it can cross the antimeridian`() {
        val box = boundsAround(LatLonE7.ofDegrees(-16.8, 179.95), RADIUS_M)
        assertTrue(box.crossesAntimeridian)
        assertTrue(box.west in 179.0..179.95 && box.east in -180.0..-179.0, "$box")
    }

    @Test
    fun `it ends where the maps end`() {
        val pole = boundsAround(LatLonE7.ofDegrees(85.0, 30.0), 200_000.0)
        assertEquals(BoundingBox.MAX_LATITUDE, pole.side(true), TINY)
        assertTrue(abs(pole.side(false) - 83.2) < 0.1, "$pole")
        val world = boundsAround(LatLonE7.ofDegrees(10.0, 30.0), 15_000_000.0)
        assertEquals(BoundingBox.WORLD, world)
    }

    private companion object {
        const val RADIUS_M = 20_000.0
        const val TINY = 1e-6
    }
}
