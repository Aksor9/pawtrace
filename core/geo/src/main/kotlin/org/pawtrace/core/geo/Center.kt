package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7

/**
 * The middle of some positions of the same area: the median of their latitudes and that of their longitudes.
 * A wrong position far away hardly moves it, unlike the mean.
 */
public fun medianOf(positions: List<LatLonE7>): LatLonE7 {
    require(positions.isNotEmpty()) { "No positions" }
    // From one of them, because they can be on both sides of the antimeridian.
    val base = positions.first()
    val east = positions.map { normalizeLongitude(it.longitude - base.longitude) }.median()
    return LatLonE7.ofDegrees(
        positions.map { it.latitude }.median(),
        normalizeLongitude(base.longitude + east),
    )
}

private fun List<Double>.median(): Double {
    val sorted = sorted()
    return (sorted[(size - 1) / 2] + sorted[size / 2]) / 2
}
