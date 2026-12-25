package org.pawtrace.core.model

import java.math.BigDecimal
import kotlin.math.roundToInt

/** A WGS84 position in units of 1e-7 degrees, exactly as Meshtastic sends it (SDD §10.2). */
public data class LatLonE7(
    public val latE7: Int,
    public val lonE7: Int,
) {
    init {
        require(latE7 in -MAX_LATITUDE_E7..MAX_LATITUDE_E7) { "Latitude out of range" }
        require(lonE7 in -MAX_LONGITUDE_E7..MAX_LONGITUDE_E7) { "Longitude out of range" }
    }

    public val latitude: Double
        get() = latE7 / UNITS_PER_DEGREE

    public val longitude: Double
        get() = lonE7 / UNITS_PER_DEGREE

    /** With all its decimals and never with an exponent, for the files that other programs read. */
    public val latitudeText: String
        get() = decimal(latE7)

    /** As [latitudeText]. */
    public val longitudeText: String
        get() = decimal(lonE7)

    /** (0, 0) means "no position" in the protocol: ingestion discards it. */
    public val isZero: Boolean
        get() = latE7 == 0 && lonE7 == 0

    public companion object {
        public const val UNITS_PER_DEGREE: Double = 1e7
        private const val DECIMALS = 7
        private const val MAX_LATITUDE_E7 = 900_000_000
        private const val MAX_LONGITUDE_E7 = 1_800_000_000
        private const val MAX_LATITUDE = 90.0
        private const val MAX_LONGITUDE = 180.0

        private fun decimal(e7: Int) = BigDecimal.valueOf(e7.toLong(), DECIMALS).toPlainString()

        public fun ofDegrees(
            latitude: Double,
            longitude: Double,
        ): LatLonE7 {
            require(latitude in -MAX_LATITUDE..MAX_LATITUDE) { "Latitude out of range" }
            require(longitude in -MAX_LONGITUDE..MAX_LONGITUDE) { "Longitude out of range" }
            return LatLonE7(
                (latitude * UNITS_PER_DEGREE).roundToInt(),
                (longitude * UNITS_PER_DEGREE).roundToInt(),
            )
        }

        /** The position, or `null` if there is no such place. */
        public fun ofDegreesOrNull(
            latitude: Double,
            longitude: Double,
        ): LatLonE7? {
            val valid = latitude in -MAX_LATITUDE..MAX_LATITUDE && longitude in -MAX_LONGITUDE..MAX_LONGITUDE
            return if (valid) ofDegrees(latitude, longitude) else null
        }

        /** The position, or `null` if the raw values are outside the valid range. */
        public fun ofE7OrNull(
            latE7: Int,
            lonE7: Int,
        ): LatLonE7? {
            val valid =
                latE7 in -MAX_LATITUDE_E7..MAX_LATITUDE_E7 && lonE7 in -MAX_LONGITUDE_E7..MAX_LONGITUDE_E7
            return if (valid) LatLonE7(latE7, lonE7) else null
        }
    }
}
