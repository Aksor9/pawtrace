package org.pawtrace.core.geo

import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7

/** Whether the shape contains [position]. The inside of a hole is outside. */
public operator fun Geofence.Shape.contains(position: LatLonE7): Boolean =
    when (this) {
        is Geofence.Shape.Circle -> Geodesy.distanceM(center, position) <= radiusM
        is Geofence.Shape.Polygon -> position.isInside(outer) && holes.none(position::isInside)
    }

/**
 * Ray casting towards the east. Longitudes are relative to the point and continuous along the ring,
 * so that it may cross the antimeridian.
 */
private fun LatLonE7.isInside(ring: List<LatLonE7>): Boolean {
    var inside = false
    var lonA = normalizeLongitude(ring.first().longitude - longitude)
    ring.forEachIndexed { index, a ->
        val b = ring[(index + 1) % ring.size]
        val lonB = lonA + normalizeLongitude(b.longitude - a.longitude)
        if ((a.latitude > latitude) != (b.latitude > latitude)) {
            val crossing = lonA + (latitude - a.latitude) / (b.latitude - a.latitude) * (lonB - lonA)
            if (crossing > 0) inside = !inside
        }
        lonA = lonB
    }
    return inside
}
