package org.pawtrace.core.maps.pmtiles

import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TileIdsTest {
    @Test
    fun `the examples of the specification`() {
        val examples =
            mapOf(
                TileCoord(0, 0, 0) to 0L,
                TileCoord(1, 0, 0) to 1L,
                TileCoord(1, 0, 1) to 2L,
                TileCoord(1, 1, 1) to 3L,
                TileCoord(1, 1, 0) to 4L,
                TileCoord(2, 0, 0) to 5L,
                TileCoord(12, 3423, 1763) to 19_078_479L,
            )
        assertEquals(examples, examples.mapValues { (tile, _) -> TileIds.of(tile) })
        assertEquals(examples.keys.toList(), examples.values.map(TileIds::toTile))
    }

    @Test
    fun `each tile has its own number, and the next one is beside it`() {
        val z = 5
        val tiles = (TileIds.firstOf(z) until TileIds.firstOf(z + 1)).map(TileIds::toTile)
        assertEquals((1 shl z) * (1 shl z), tiles.toSet().size)
        assertEquals(setOf(z), tiles.map { it.z }.toSet())
        val steps = tiles.zipWithNext { a, b -> abs(a.x - b.x) + abs(a.y - b.y) }
        assertEquals(setOf(1), steps.toSet())
    }

    @Test
    fun `it goes and comes back in every zoom`() {
        val random = Random(5)
        TileCoord.ZOOMS.forEach { z ->
            repeat(100) {
                val tile = TileCoord(z, random.nextInt(1 shl z), random.nextInt(1 shl z))
                assertEquals(tile, TileIds.toTile(TileIds.of(tile)))
            }
        }
        val last = (1 shl TileCoord.ZOOMS.last) - 1
        assertEquals(TileIds.end - 1, TileIds.of(TileCoord(TileCoord.ZOOMS.last, last, 0)))
        assertFailsWith<IllegalArgumentException> { TileIds.toTile(TileIds.end) }
    }
}
