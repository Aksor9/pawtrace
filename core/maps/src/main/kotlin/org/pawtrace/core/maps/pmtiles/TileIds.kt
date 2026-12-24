package org.pawtrace.core.maps.pmtiles

/**
 * The number that PMTiles gives to each tile: first all those of zoom 0, then those of zoom 1, and so on.
 * Inside a zoom they follow a [Hilbert curve](https://en.wikipedia.org/wiki/Hilbert_curve), so that tiles that
 * are close on the map are close in the file.
 */
internal object TileIds {
    /** The number after the last tile of the last zoom. */
    val end: Long = firstOf(TileCoord.ZOOMS.last + 1)

    /** Number of the first tile of a zoom, which is how many there are in the previous ones: 0, 1, 5, 21… */
    fun firstOf(z: Int): Long = ((1L shl (2 * z)) - 1) / TILES_LESS_ONE

    fun of(tile: TileCoord): Long {
        var x = tile.x
        var y = tile.y
        var id = firstOf(tile.z)
        var side = (1 shl tile.z) / 2
        while (side > 0) {
            val quadrant = Quadrant(x and side != 0, y and side != 0)
            id += side.toLong() * side * quadrant.order
            // Now inside the quadrant, turned so that the curve enters and leaves in the same corners.
            val turned = quadrant.turn(x and (side - 1), y and (side - 1), side)
            x = turned.first
            y = turned.second
            side /= 2
        }
        return id
    }

    fun toTile(id: Long): TileCoord {
        require(id in 0 until end) { "Not a tile" }
        val z = TileCoord.ZOOMS.last { firstOf(it) <= id }
        var rest = id - firstOf(z)
        var x = 0
        var y = 0
        var side = 1
        while (side < 1 shl z) {
            val quadrant = Quadrant.ofOrder((rest % TILES_PER_TILE).toInt())
            val turned = quadrant.turn(x, y, side)
            x = turned.first + if (quadrant.isEast) side else 0
            y = turned.second + if (quadrant.isSouth) side else 0
            rest /= TILES_PER_TILE
            side *= 2
        }
        return TileCoord(z, x, y)
    }

    /** Each tile of a zoom becomes four in the next one. */
    private const val TILES_PER_TILE = 4
    private const val TILES_LESS_ONE = 3
}

/** One of the four parts of a square. The curve visits them in the shape of a U. */
private enum class Quadrant(
    val isEast: Boolean,
    val isSouth: Boolean,
) {
    NORTH_WEST(false, false),
    SOUTH_WEST(false, true),
    SOUTH_EAST(true, true),
    NORTH_EAST(true, false),
    ;

    val order: Int get() = ordinal

    /** Only the two northern parts are turned. */
    fun turn(
        x: Int,
        y: Int,
        side: Int,
    ): Pair<Int, Int> =
        when {
            isSouth -> x to y
            isEast -> (side - 1 - y) to (side - 1 - x)
            else -> y to x
        }

    companion object {
        operator fun invoke(
            isEast: Boolean,
            isSouth: Boolean,
        ): Quadrant = entries.first { it.isEast == isEast && it.isSouth == isSouth }

        fun ofOrder(order: Int): Quadrant = entries[order]
    }
}
