package org.pawtrace.core.geo

import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7
import kotlin.math.abs

/** Whether the shape contains [position]. The inside of a hole is outside. */
public operator fun BoundingBox.contains(position: LatLonE7): Boolean {
    val isBeyondWest = position.lonE7 >= southWest.lonE7
    val isBeforeEast = position.lonE7 <= northEast.lonE7
    return position.latE7 in southWest.latE7..northEast.latE7 &&
        (if (crossesAntimeridian) isBeyondWest || isBeforeEast else isBeyondWest && isBeforeEast)
}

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

/** The smallest rectangle with everything that is within [radiusM] metres of [center]. */
public fun boundsAround(
    center: LatLonE7,
    radiusM: Double,
): BoundingBox {
    val south = latitudeAt(center, SOUTH_DEG, radiusM)
    val north = latitudeAt(center, NORTH_DEG, radiusM)
    // A degree of longitude is shorter near the poles, so that side of the circle needs more of them.
    val widest = maxOf(abs(south), abs(north))
    val degreeM = Geodesy.distanceM(LatLonE7.ofDegrees(widest, 0.0), LatLonE7.ofDegrees(widest, 1.0))
    val halfWidth = radiusM / degreeM
    val isWholeTurn = halfWidth >= HALF_TURN_DEG
    val west = if (isWholeTurn) -HALF_TURN_DEG else normalizeLongitude(center.longitude - halfWidth)
    val east = if (isWholeTurn) HALF_TURN_DEG else normalizeLongitude(center.longitude + halfWidth)
    return BoundingBox(LatLonE7.ofDegrees(south, west), LatLonE7.ofDegrees(north, east))
}

/** From the west to the east, at the middle latitude. */
public val BoundingBox.widthM: Double
    get() {
        val degrees = if (crossesAntimeridian) east - west + 2 * HALF_TURN_DEG else east - west
        val latitude = (southWest.latitude + northEast.latitude) / 2
        return degrees * Geodesy.distanceM(LatLonE7.ofDegrees(latitude, 0.0), LatLonE7.ofDegrees(latitude, 1.0))
    }

public val BoundingBox.heightM: Double
    get() = Geodesy.distanceM(LatLonE7(southWest.latE7, 0), LatLonE7(northEast.latE7, 0))

/** The latitude at some distance to the north or to the south, without going beyond the maps. */
private fun latitudeAt(
    center: LatLonE7,
    bearingDeg: Double,
    distanceM: Double,
): Double {
    val limit = BoundingBox.MAX_LATITUDE
    val isNorth = bearingDeg == NORTH_DEG
    val edge = if (isNorth) limit else -limit
    val start = LatLonE7.ofDegrees(center.latitude.coerceIn(-limit, limit), 0.0)
    val toEdge = Geodesy.distanceM(start, LatLonE7.ofDegrees(edge, 0.0))
    return if (distanceM >= toEdge) edge else Geodesy.destination(start, bearingDeg, distanceM).latitude
}

private const val NORTH_DEG = 0.0
private const val SOUTH_DEG = 180.0
private const val HALF_TURN_DEG = 180.0
