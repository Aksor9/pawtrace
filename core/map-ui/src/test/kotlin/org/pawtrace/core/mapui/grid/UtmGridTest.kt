package org.pawtrace.core.mapui.grid

import org.junit.Test
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.geo.Utm
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.model.LatLonE7
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UtmGridTest {
    private val valley = LatLonE7.ofDegrees(42.6955, 0.8520)

    private fun viewport(
        center: LatLonE7 = valley,
        zoom: Double = 14.0,
    ) = MapViewport(center, zoom, widthDp = 400f, heightDp = 800f)

    private fun gridAt(viewport: MapViewport) = assertNotNull(UtmGrid.around(viewport))

    @Test
    fun `lines are on whole metres of the UTM grid`() =
        gridAt(viewport()).lines().forEach { line ->
            val utm = line.points.map { assertNotNull(Utm.fromLatLon(it)) }
            val isMeridian = utm.first().easting.roundToLong() == utm.last().easting.roundToLong()
            val coordinates = utm.map { if (isMeridian) it.easting else it.northing }
            coordinates.forEach { assertEquals(0.0, it.fromNearestMultipleOf(500), 0.02) }
        }

    private fun Double.fromNearestMultipleOf(step: Int) = abs(this - (this / step).roundToLong() * step)

    @Test
    fun `it covers more than the screen`() {
        val viewport = viewport()
        val grid = gridAt(viewport)
        assertTrue(grid.covers(viewport))
        val farthest = grid.lines().flatMap { it.points }.maxOf { Geodesy.distanceM(viewport.center, it) }
        assertTrue(farthest > viewport.radiusM)
    }

    @Test
    fun `it is good for a short movement and not for a long one`() {
        val viewport = viewport()
        val grid = gridAt(viewport)

        fun movedBy(meters: Double) = viewport.copy(center = Geodesy.destination(valley, 90.0, meters))
        assertTrue(grid.covers(movedBy(viewport.radiusM / 2)))
        assertFalse(grid.covers(movedBy(viewport.radiusM * 1.5)))
        assertFalse(grid.covers(viewport.copy(zoom = viewport.zoom - 2)))
    }

    @Test
    fun `squares are neither too small nor too large at any zoom`() =
        (8..20).forEach { zoom ->
            val viewport = viewport(zoom = zoom.toDouble())
            val lines = gridAt(viewport).lines()
            assertTrue(lines.size in 8..100, "${lines.size} lines at zoom $zoom")
        }

    @Test
    fun `kilometres have their number`() {
        // 742 km east and 4731 km north are on paper maps of the area.
        val labels = gridAt(viewport()).lines().mapNotNull { it.label }
        val utm = assertNotNull(Utm.fromLatLon(valley))
        assertTrue((utm.easting / 1000).toInt().toString() in labels)
        assertTrue((utm.northing / 1000).toInt().toString() in labels)
    }

    @Test
    fun `lines between kilometres do not have a number`() {
        val lines = gridAt(viewport(zoom = 17.0)).lines()
        assertTrue(lines.any { it.label == null })
        assertTrue(lines.filter { it.label != null }.all { it.isMain })
    }

    @Test
    fun `it works on both sides of the equator`() {
        val north = gridAt(viewport(LatLonE7.ofDegrees(0.001, 10.0))).lines()
        val south = gridAt(viewport(LatLonE7.ofDegrees(-0.001, 10.0))).lines()
        listOf(north, south).forEach { lines ->
            val latitudes = lines.flatMap { it.points }.map { it.latitude }
            assertTrue(latitudes.min() < 0 && latitudes.max() > 0)
        }
    }

    @Test
    fun `there is none near the poles nor for half a continent`() {
        assertNull(UtmGrid.around(viewport(LatLonE7.ofDegrees(89.0, 0.0))))
        assertNull(UtmGrid.around(viewport(zoom = 3.0)))
    }
}
