package org.pawtrace.core.maps.pmtiles

import org.pawtrace.core.model.BoundingBox
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

/** The tiles that touch an area, as ranges of their numbers ([TileIds]), sorted and with gaps between them. */
internal class TileCover private constructor(
    val ranges: List<LongRange>,
) {
    val tiles: Long get() = ranges.sumOf { it.last - it.first + 1 }

    /** The parts of [range] that are in the area. */
    fun within(range: LongRange): List<LongRange> {
        val found = ranges.binarySearchBy(range.first) { it.last }
        return ranges
            .listIterator(if (found >= 0) found else -found - 1)
            .asSequence()
            .takeWhile { it.first <= range.last }
            .map { maxOf(it.first, range.first)..minOf(it.last, range.last) }
            .toList()
    }

    companion object {
        /** The whole world. */
        fun ofAll(zooms: IntRange): TileCover =
            TileCover(listOf(TileIds.firstOf(zooms.first)..<TileIds.firstOf(zooms.last + 1)))

        fun of(
            bounds: BoundingBox,
            zooms: IntRange,
        ): TileCover = TileCover(buildList { zooms.forEach { z -> addPart(0, 0, Rectangle.of(bounds, z)) } })

        /**
         * Adds the tiles inside one of a lower zoom, which are consecutive. So a big area does not need to go
         * through each tile, only through those of its border.
         */
        private fun MutableList<LongRange>.addPart(
            z: Int,
            index: Long,
            wanted: Rectangle,
        ) {
            val tile = TileIds.toTile(TileIds.firstOf(z) + index)
            val side = 1 shl (wanted.z - z)
            val columns = tile.x * side..<(tile.x + 1) * side
            val rows = tile.y * side..<(tile.y + 1) * side
            if (wanted.contains(columns, rows)) {
                val count = side.toLong() * side
                addJoined(TileIds.firstOf(wanted.z) + index * count, count)
            } else if (wanted.touches(columns, rows)) {
                repeat(PARTS) { addPart(z + 1, index * PARTS + it, wanted) }
            }
        }

        private fun MutableList<LongRange>.addJoined(
            first: Long,
            count: Long,
        ) {
            val start = lastOrNull()?.takeIf { it.last + 1 == first }?.also { removeAt(lastIndex) }?.first ?: first
            add(start..<first + count)
        }

        private const val PARTS = 4
    }
}

/** An area in tiles of one zoom. It has two groups of columns if it crosses the antimeridian. */
private class Rectangle(
    val z: Int,
    val columns: List<IntRange>,
    val rows: IntRange,
) {
    fun touches(
        otherColumns: IntRange,
        otherRows: IntRange,
    ): Boolean = columns.any { it.overlaps(otherColumns) } && rows.overlaps(otherRows)

    fun contains(
        otherColumns: IntRange,
        otherRows: IntRange,
    ): Boolean = columns.any { it.covers(otherColumns) } && rows.covers(otherRows)

    private fun IntRange.overlaps(other: IntRange) = first <= other.last && other.first <= last

    private fun IntRange.covers(other: IntRange) = first <= other.first && other.last <= last

    companion object {
        private const val DEGREES = 360

        fun of(
            bounds: BoundingBox,
            z: Int,
        ): Rectangle {
            val west = column(bounds.west, z)
            val east = column(bounds.east, z)
            val columns = if (bounds.crossesAntimeridian) listOf(west..<(1 shl z), 0..east) else listOf(west..east)
            return Rectangle(z, columns, row(bounds.northEast.latitude, z)..row(bounds.southWest.latitude, z))
        }

        private fun column(
            longitude: Double,
            z: Int,
        ) = cell(longitude / DEGREES, z)

        /** With the Mercator projection of web maps, which does not reach the poles. */
        private fun row(
            latitude: Double,
            z: Int,
        ) = cell(-asinh(tan(Math.toRadians(latitude))) / (2 * PI), z)

        /** @param fraction of the width of the world, from its centre. */
        private fun cell(
            fraction: Double,
            z: Int,
        ) = floor((fraction + 1 / 2.0) * (1 shl z)).toInt().coerceIn(0, (1 shl z) - 1)
    }
}
