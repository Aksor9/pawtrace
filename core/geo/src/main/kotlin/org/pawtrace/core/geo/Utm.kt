package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.atanh
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/** A position in the Universal Transverse Mercator grid, WGS84 datum. */
public data class UtmCoordinate(
    public val zone: Int,
    /** Latitude band, from C to X without I or O. */
    public val band: Char,
    public val easting: Double,
    public val northing: Double,
) {
    init {
        require(zone in 1..60) { "Zone out of range" }
        require(band in Utm.BANDS) { "Unknown band" }
    }

    public val isNorthern: Boolean
        get() = band >= 'N'
}

/** WGS84 to UTM and back, with Krüger's series to the fourth order (error well below a millimetre). */
public object Utm {
    internal const val BANDS: String = "CDEFGHJKLMNPQRSTUVWX"

    private const val MIN_LATITUDE = -80.0
    private const val MAX_LATITUDE = 84.0
    private const val SCALE = 0.9996
    private const val FALSE_EASTING = 500_000.0
    private const val FALSE_NORTHING = 10_000_000.0

    private const val N = Wgs84.F / (2 - Wgs84.F)
    private const val N2 = N * N
    private const val N3 = N2 * N
    private const val N4 = N3 * N
    private const val RECTIFYING_RADIUS = Wgs84.A / (1 + N) * (1 + N2 / 4 + N4 / 64)

    private val ALPHA =
        doubleArrayOf(
            N / 2 - 2 * N2 / 3 + 5 * N3 / 16 + 41 * N4 / 180,
            13 * N2 / 48 - 3 * N3 / 5 + 557 * N4 / 1440,
            61 * N3 / 240 - 103 * N4 / 140,
            49561 * N4 / 161280,
        )
    private val BETA =
        doubleArrayOf(
            N / 2 - 2 * N2 / 3 + 37 * N3 / 96 - N4 / 360,
            N2 / 48 + N3 / 15 - 437 * N4 / 1440,
            17 * N3 / 480 - 37 * N4 / 840,
            4397 * N4 / 161280,
        )
    private val ECCENTRICITY = sqrt(Wgs84.F * (2 - Wgs84.F))

    /** The UTM position, or `null` near the poles, where UTM is not defined. */
    public fun fromLatLon(position: LatLonE7): UtmCoordinate? {
        if (position.latitude !in MIN_LATITUDE..MAX_LATITUDE) return null
        val zone = zoneOf(position)
        val phi = position.latitude.toRadians()
        val lambda = normalizeLongitude(position.longitude - centralMeridian(zone)).toRadians()

        val t = sinh(atanh(sin(phi)) - ECCENTRICITY * atanh(ECCENTRICITY * sin(phi)))
        val xi0 = atan2(t, cos(lambda))
        val eta0 = asinh(sin(lambda) / hypot(t, cos(lambda)))
        var xi = xi0
        var eta = eta0
        ALPHA.forEachIndexed { index, coefficient ->
            val k = 2 * (index + 1)
            xi += coefficient * sin(k * xi0) * cosh(k * eta0)
            eta += coefficient * cos(k * xi0) * sinh(k * eta0)
        }
        val northing = SCALE * RECTIFYING_RADIUS * xi
        return UtmCoordinate(
            zone = zone,
            band = bandOf(position.latitude),
            easting = FALSE_EASTING + SCALE * RECTIFYING_RADIUS * eta,
            northing = if (position.latitude < 0) northing + FALSE_NORTHING else northing,
        )
    }

    public fun toLatLon(utm: UtmCoordinate): LatLonE7 {
        val northing = if (utm.isNorthern) utm.northing else utm.northing - FALSE_NORTHING
        val xi = northing / (SCALE * RECTIFYING_RADIUS)
        val eta = (utm.easting - FALSE_EASTING) / (SCALE * RECTIFYING_RADIUS)
        var xi0 = xi
        var eta0 = eta
        BETA.forEachIndexed { index, coefficient ->
            val k = 2 * (index + 1)
            xi0 -= coefficient * sin(k * xi) * cosh(k * eta)
            eta0 -= coefficient * cos(k * xi) * sinh(k * eta)
        }
        val tauPrime = sin(xi0) / hypot(sinh(eta0), cos(xi0))
        val lambda = atan2(sinh(eta0), cos(xi0))
        return LatLonE7.ofDegrees(
            atan(geographicTangent(tauPrime)).toDegrees(),
            normalizeLongitude(centralMeridian(utm.zone) + lambda.toDegrees()),
        )
    }

    /** Tangent of the geographic latitude from that of the conformal one, by Newton's method. */
    private fun geographicTangent(tauPrime: Double): Double {
        var tau = tauPrime
        repeat(5) {
            val root = sqrt(1 + tau * tau)
            val sigma = sinh(ECCENTRICITY * atanh(ECCENTRICITY * tau / root))
            val estimate = tau * sqrt(1 + sigma * sigma) - sigma * root
            val e2 = ECCENTRICITY * ECCENTRICITY
            tau += (tauPrime - estimate) / sqrt(1 + estimate * estimate) *
                (1 + (1 - e2) * tau * tau) / ((1 - e2) * root)
        }
        return tau
    }

    private fun centralMeridian(zone: Int): Double = zone * 6.0 - 183

    private fun bandOf(latitude: Double): Char =
        BANDS[floor((latitude - MIN_LATITUDE) / 8).toInt().coerceAtMost(BANDS.lastIndex)]

    private fun zoneOf(position: LatLonE7): Int {
        val longitude = normalizeLongitude(position.longitude)
        val regular = floor((longitude + 180) / 6).toInt() + 1
        return when (bandOf(position.latitude)) {
            'V' -> if (longitude >= 3.0 && longitude < 12.0) 32 else regular
            'X' -> svalbardZone(longitude) ?: regular
            else -> regular
        }
    }

    /** Svalbard uses four wide zones instead of seven. */
    private fun svalbardZone(longitude: Double): Int? =
        when {
            longitude < 0.0 || longitude >= 42.0 -> null
            longitude < 9.0 -> 31
            longitude < 21.0 -> 33
            longitude < 33.0 -> 35
            else -> 37
        }
}
