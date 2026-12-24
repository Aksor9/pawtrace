package org.pawtrace.core.mapui.camera

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Test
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
}
