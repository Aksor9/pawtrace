package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Error that a Meshtastic channel adds on purpose to the positions, for privacy.
 *
 * The firmware keeps the first bits of each coordinate and moves the result to the centre of the cell
 * that they describe, so the real position can be anywhere in that cell.
 */
public object PrivacyTruncation {
    private const val COORDINATE_BITS = 32

    /** Distance from [position] to the farthest corner of its cell, in metres. Zero with all the bits. */
    public fun radiusM(
        position: LatLonE7,
        precisionBits: Int,
    ): Double {
        require(precisionBits in 1..COORDINATE_BITS) { "Precision bits out of range" }
        if (precisionBits == COORDINATE_BITS) return 0.0
        val halfCellDeg = 2.0.pow(COORDINATE_BITS - 1 - precisionBits) / LatLonE7.UNITS_PER_DEGREE
        val halfCellM = halfCellDeg.toRadians() * Wgs84.A
        // A cell is widest at its side closest to the equator.
        val widestLatitude = (abs(position.latitude) - halfCellDeg).coerceAtLeast(0.0)
        return hypot(halfCellM, halfCellM * cos(widestLatitude.toRadians()))
    }
}
