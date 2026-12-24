package org.pawtrace.core.maps.pmtiles

import org.junit.Test
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TileCoverTest {
    private fun box(
        west: Double,
        south: Double,
        east: Double,
        north: Double,
    ) = BoundingBox(LatLonE7.ofDegrees(south, west), LatLonE7.ofDegrees(north, east))

    private val TileCover.coords: Set<TileCoord>
        get() = ranges.flatMap { range -> range.map(TileIds::toTile) }.toSet()

    /** The slow way: where the edges of the tile are, and if they are inside. */
    private fun TileCoord.touches(box: BoundingBox): Boolean {
        val side = (1 shl z).toDouble()

        fun longitude(x: Int) = x / side * 360 - 180

        fun latitude(y: Int) = Math.toDegrees(atan(sinh(PI * (1 - 2 * y / side))))
        val inRows = latitude(y + 1) <= box.northEast.latitude && latitude(y) >= box.southWest.latitude
        val fromWest = longitude(x + 1) >= box.west
        val toEast = longitude(x) <= box.east
        return inRows && if (box.crossesAntimeridian) fromWest || toEast else fromWest && toEast
    }

    @Test
    fun `it has the same tiles as looking at them one by one`() {
        val random = Random(7)
        repeat(200) {
            val latitudes = List(2) { random.nextDouble(-85.0, 85.0) }.sorted()
            val box =
                box(random.nextDouble(-180.0, 180.0), latitudes[0], random.nextDouble(-180.0, 180.0), latitudes[1])
            val expected = (0L..<TileIds.firstOf(6)).map(TileIds::toTile).filter { it.touches(box) }.toSet()
            assertEquals(expected, TileCover.of(box, 0..5).coords, "$box")
        }
    }

    @Test
    fun `the ranges are sorted and with gaps between them`() {
        val ranges = TileCover.of(box(-20.0, 30.0, 15.0, 55.0), 0..9).ranges
        assertTrue(ranges.zipWithNext { a, b -> a.last + 1 < b.first }.all { it })
    }

    @Test
    fun `the whole world is one range, in any detail`() {
        val world = TileCover.of(box(-180.0, -90.0, 180.0, 90.0), TileCoord.ZOOMS)
        assertEquals(listOf(0L..<TileIds.end), world.ranges)
    }

    @Test
    fun `a point has one tile in each zoom`() {
        // Example of the OpenStreetMap wiki, "Slippy map tilenames".
        val cover = TileCover.of(box(139.7006793, 35.6590699, 139.7006793, 35.6590699), 0..18)
        assertEquals(19, cover.tiles)
        assertTrue(TileCoord(18, 232_798, 103_246) in cover.coords)
    }

    @Test
    fun `the part of some tiles that is inside`() {
        val cover = TileCover.of(box(-20.0, 30.0, 15.0, 55.0), 3..6)
        val all = cover.ranges.flatten()
        listOf(all.first()..all.last(), 0L..<TileIds.end, all[5]..all[9], 0L..all.first(), all.last()..TileIds.end)
            .forEach { range -> assertEquals(all.filter { it in range }, cover.within(range).flatten()) }
        assertEquals(emptyList(), cover.within(0L..<all.first()))
        assertEquals(emptyList(), cover.within(all.last() + 1..TileIds.end))
    }
}
