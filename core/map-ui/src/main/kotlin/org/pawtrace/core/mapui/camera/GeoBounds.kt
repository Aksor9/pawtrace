package org.pawtrace.core.mapui.camera

import org.pawtrace.core.model.LatLonE7

/** The smallest rectangle with some positions. [east] is above 180 if it crosses the antimeridian. */
internal data class GeoBounds(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
) {
    companion object {
        private const val TURN = 360.0

        fun of(positions: Collection<LatLonE7>): GeoBounds? {
            if (positions.isEmpty()) return null
            val longitudes = positions.map { it.longitude }.distinct().sorted()
            // The rectangle is what remains of the globe after taking out its widest empty strip.
            val nextOnes = longitudes.drop(1) + (longitudes.first() + TURN)
            val east = longitudes.zip(nextOnes).maxBy { (from, to) -> to - from }.first
            val west = longitudes.firstOrNull { it > east } ?: longitudes.first()
            return GeoBounds(
                south = positions.minOf { it.latitude },
                west = west,
                north = positions.maxOf { it.latitude },
                east = if (east < west) east + TURN else east,
            )
        }
    }
}
