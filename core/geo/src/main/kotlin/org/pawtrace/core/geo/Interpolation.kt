package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7

/**
 * The point at a [part] of the way from this one to a near one. It goes in a straight line on the grid, which is much
 * faster than [Geodesy.destination]: at the latitude of the Pyrenees, it is 2 cm away from the real way in 1 km, and
 * 2 m in 10 km.
 */
public fun LatLonE7.towards(
    other: LatLonE7,
    part: Double,
): LatLonE7 {
    require(part in 0.0..1.0) { "Expected a part of the way" }
    val turn = normalizeLongitude(other.longitude - longitude)
    return LatLonE7.ofDegrees(
        latitude + (other.latitude - latitude) * part,
        normalizeLongitude(longitude + turn * part),
    )
}
