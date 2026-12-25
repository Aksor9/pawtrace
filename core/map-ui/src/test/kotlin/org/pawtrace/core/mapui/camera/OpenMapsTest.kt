package org.pawtrace.core.mapui.camera

import org.junit.Test
import org.pawtrace.core.mapui.style.region
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import kotlin.test.assertEquals

class OpenMapsTest {
    private val here = region("here")

    /** One degree of latitude away: some 110 km. */
    private val north = region("north", latitude = 43.6)

    private fun look(
        latitude: Double = 42.6,
        longitude: Double = 0.7,
        zoom: Double = 14.0,
    ) = MapViewport(LatLonE7.ofDegrees(latitude, longitude), zoom, widthDp = 400f, heightDp = 800f)

    private fun List<OfflineRegion>.names() = map { it.name }

    @Test
    fun `only the maps that can be seen are open`() {
        val maps = listOf(north, here)
        assertEquals(listOf(here), OpenMaps(maps, look()).after(emptyList()))
        assertEquals(emptyList(), OpenMaps(maps, look(latitude = 0.0)).after(emptyList()))
        assertEquals(listOf("here", "north"), OpenMaps(maps, look(zoom = 7.0)).after(emptyList()).names())
    }

    @Test
    fun `a map is not closed until another one opens`() {
        val maps = listOf(here, north)
        val between = OpenMaps(maps, look(latitude = 43.1)).after(listOf(here))
        assertEquals(listOf(here), between)
        assertEquals(listOf(north), OpenMaps(maps, look(latitude = 43.6)).after(between))
    }

    @Test
    fun `a map opens before it is on the screen`() {
        // From the middle of the screen to a side there are 200 dp, and to a corner less than 450.
        val edge = 42.7
        val metersPerDp = look().metersPerDp
        val outside = look(latitude = edge + 460 * metersPerDp / 111_320)
        assertEquals(listOf(here), OpenMaps(listOf(here), outside).after(emptyList()))
    }

    @Test
    fun `a map without a file is not open, and one with a new file is`() {
        val downloading = here.copy(filePath = null)
        assertEquals(emptyList(), OpenMaps(listOf(downloading), look()).after(emptyList()))
        val newer = here.copy(filePath = "/maps/newer")
        assertEquals(listOf(newer), OpenMaps(listOf(newer), look()).after(listOf(here)))
        assertEquals(emptyList(), OpenMaps(emptyList(), look()).after(listOf(here)))
    }

    @Test
    fun `the most detailed map covers the others`() {
        val detailed = region("a", maxZoom = 15)
        val rough = region("b", maxZoom = 10, halfSide = 1.0)
        assertEquals(listOf(rough, detailed), OpenMaps(listOf(detailed, rough), look()).after(emptyList()))
    }

    @Test
    fun `from afar only the closest ones are open, always the same`() {
        val maps = (0 until 12).map { region("$it", latitude = 42.6 + it * 0.3) }
        val relief =
            maps.map {
                it.copy(
                    id = RegionId("relief ${it.name}"),
                    look = it.look.copy(MapSourceKind.ELEVATION),
                )
            }
        val open = OpenMaps(maps + relief, look(zoom = 5.0)).after(emptyList())
        assertEquals((0 until 8).map { "$it" }.toSet(), open.names().toSet())
        assertEquals(16, open.size)
        assertEquals(open, OpenMaps(maps + relief, look(latitude = 45.0, zoom = 5.0)).after(open))
    }

    @Test
    fun `a map can cross the antimeridian`() {
        val fiji = here.copy(bounds = BoundingBox(LatLonE7.ofDegrees(-18.0, 179.0), LatLonE7.ofDegrees(-16.0, -179.0)))
        listOf(179.5, -179.5).forEach {
            assertEquals(listOf(fiji), OpenMaps(listOf(fiji), look(-17.0, it)).after(emptyList()))
        }
        assertEquals(emptyList(), OpenMaps(listOf(fiji), look(-17.0, 0.0)).after(emptyList()))
    }
}
