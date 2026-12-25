package org.pawtrace.core.model

import kotlin.time.Instant

/** Where the user is, according to the phone. */
public data class UserLocation(
    public val position: LatLonE7,
    public val time: Instant,
    /** Radius of the error, or `null` if it is unknown. */
    public val accuracyM: Double? = null,
    /** Above the sea level, and not above the ellipsoid of the GPS. */
    public val altitudeM: Double? = null,
    public val speedMps: Double? = null,
) {
    init {
        require(accuracyM == null || accuracyM >= 0.0) { "Negative accuracy" }
        require(speedMps == null || speedMps >= 0.0) { "Negative speed" }
    }
}

/** Where the user was during an outing (RF-EST-04). */
public data class UserTrackPoint(
    public val outingId: OutingId,
    public val location: UserLocation,
)

/** Where the top of the phone points. */
public data class Heading(
    /** Clockwise from the true north, in `[0, 360)`. The declination is already applied (REV-08). */
    public val trueDegrees: Double,
    /** The compass is not reliable until the user calibrates it. */
    public val needsCalibration: Boolean = false,
) {
    init {
        require(trueDegrees >= 0.0 && trueDegrees < FULL_TURN) { "Heading out of range" }
    }

    private companion object {
        const val FULL_TURN = 360.0
    }
}
