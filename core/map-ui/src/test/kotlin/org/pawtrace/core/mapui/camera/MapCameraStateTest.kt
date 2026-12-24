package org.pawtrace.core.mapui.camera

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapCameraStateTest {
    private val luna = LatLonE7.ofDegrees(42.70, 0.85)
    private val nala = LatLonE7.ofDegrees(42.69, 0.87)

    @Test
    fun `the last request waits for the map`() =
        runTest {
            val camera = MapCameraState()
            camera.fit(listOf(luna, nala))
            camera.centerOn(luna)
            camera.moves.test {
                assertEquals(CameraMove.Center(luna, MapCameraState.CLOSE_ZOOM), awaitItem())
                camera.keepOn(nala)
                assertEquals(CameraMove.Center(nala, minZoom = 0.0), awaitItem())
                camera.faceNorth()
                assertEquals(CameraMove.FaceNorth, awaitItem())
            }
        }

    @Test
    fun `fitting nothing does not move the camera`() =
        runTest {
            val camera = MapCameraState()
            camera.fit(emptyList())
            camera.moves.test { expectNoEvents() }
        }

    @Test
    fun `bounds contain all the positions`() =
        assertEquals(GeoBounds(42.69, 0.85, 42.70, 0.87), GeoBounds.of(listOf(luna, nala)))

    @Test
    fun `bounds of one position have no size`() =
        assertEquals(GeoBounds(42.70, 0.85, 42.70, 0.85), GeoBounds.of(listOf(luna, luna)))

    @Test
    fun `bounds take the short way across the antimeridian`() {
        val fiji = listOf(179.0, -179.5, 178.0).map { LatLonE7.ofDegrees(-17.0, it) }
        assertEquals(GeoBounds(-17.0, 178.0, -17.0, 180.5), GeoBounds.of(fiji))
    }

    @Test
    fun `there are no bounds without positions`() = assertNull(GeoBounds.of(emptyList()))

    @Test
    fun `the scale depends on the zoom and on the latitude`() {
        val equator = MapViewport(LatLonE7(0, 0), zoom = 0.0)
        assertEquals(78_271.5, equator.metersPerDp, 0.1)
        assertEquals(equator.metersPerDp / 8, equator.copy(zoom = 3.0).metersPerDp, 1e-6)
        val oslo = equator.copy(center = LatLonE7.ofDegrees(60.0, 10.0))
        assertEquals(equator.metersPerDp / 2, oslo.metersPerDp, 1e-6)
    }

    @Test
    fun `the radius reaches the corners`() {
        val viewport = MapViewport(luna, zoom = 14.0, widthDp = 300f, heightDp = 400f)
        assertTrue(viewport.radiusM >= 250 * viewport.metersPerDp)
    }

    @Test
    fun `an area fits in the screen, also in Fiji`() =
        runTest {
            val camera = MapCameraState()
            val fiji = BoundingBox(LatLonE7.ofDegrees(-18.0, 177.0), LatLonE7.ofDegrees(-16.0, -179.0))
            camera.show(fiji)
            camera.moves.test {
                assertEquals(
                    CameraMove.Fit(GeoBounds(-18.0, 177.0, -16.0, 181.0), MapCameraState.CLOSE_ZOOM),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `a rectangle of the screen is an area of the world`() {
        val viewport = MapViewport(LatLonE7.ofDegrees(42.65, 0.03), zoom = 12.0)
        val area = viewport.areaWithin(left = -100f, top = -200f, right = 50f, bottom = 100f)
        val northWest = LatLonE7(area.northEast.latE7, area.southWest.lonE7)
        // The scale changes a bit from one side to the other.
        assertEquals(150 * viewport.metersPerDp, Geodesy.distanceM(northWest, area.northEast), 15.0)
        assertEquals(300 * viewport.metersPerDp, Geodesy.distanceM(northWest, area.southWest), 15.0)
        assertEquals(2.0, (0.03 - area.west) / (area.east - 0.03), 1e-3)
        assertTrue(area.southWest.latitude < 42.65 && area.northEast.latitude > 42.65)
    }

    @Test
    fun `from very far the area is the whole world`() {
        val world = MapViewport(LatLonE7.ofDegrees(10.0, 20.0), zoom = 0.0).areaWithin(-300f, -600f, 300f, 600f)
        assertEquals(BoundingBox.WORLD.west to BoundingBox.WORLD.east, world.west to world.east)
        assertEquals(BoundingBox.MAX_LATITUDE, world.northEast.latitude, 1e-4)
        assertEquals(-BoundingBox.MAX_LATITUDE, world.southWest.latitude, 1e-4)
    }

    @Test
    fun `an area crosses the antimeridian`() {
        val area = MapViewport(LatLonE7.ofDegrees(-17.0, 179.0), zoom = 5.0).areaWithin(-100f, -100f, 100f, 100f)
        assertTrue(area.crossesAntimeridian)
        assertEquals(179.0 - 100 * 360 / (512 * 32.0), area.west, 1e-6)
        assertEquals(179.0 + 100 * 360 / (512 * 32.0) - 360, area.east, 1e-6)
    }
}
