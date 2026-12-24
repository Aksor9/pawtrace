package org.pawtrace.core.maps.pmtiles

/** A tile of the grid of web maps. [x] grows to the east and [y] to the south. */
data class TileCoord(
    val z: Int,
    val x: Int,
    val y: Int,
) {
    init {
        require(z in ZOOMS) { "Zoom out of range" }
        require(x in 0 until (1 shl z) && y in 0 until (1 shl z)) { "Tile out of its zoom" }
    }

    companion object {
        /** With more, the coordinates do not fit in an [Int]. No map goes so far. */
        val ZOOMS: IntRange = 0..30
    }
}
