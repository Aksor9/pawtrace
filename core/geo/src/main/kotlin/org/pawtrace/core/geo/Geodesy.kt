package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.time.Duration
import kotlin.time.DurationUnit

/**
 * Distances and bearings on the WGS84 ellipsoid, with Vincenty's formulae.
 *
 * The inverse formula does not converge for nearly antipodal points. There, distance and bearing
 * fall back to a sphere, whose error stays below 0.6 %.
 */
public object Geodesy {
    private const val MAX_ITERATIONS = 200
    private const val CONVERGENCE = 1e-12
    private const val METERS_PER_KM = 1000

    /** Geodesic distance in metres. */
    public fun distanceM(
        from: LatLonE7,
        to: LatLonE7,
    ): Double = if (from == to) 0.0 else inverse(from, to)?.distanceM ?: haversineM(from, to)

    /** The speed of a straight line between two points. Without time in between, it is infinite. */
    public fun speedKmh(
        from: LatLonE7,
        to: LatLonE7,
        duration: Duration,
    ): Double = speedKmh(distanceM(from, to), duration)

    /** Without time to do it, it is infinite. */
    public fun speedKmh(
        distanceM: Double,
        duration: Duration,
    ): Double =
        if (duration.isPositive()) {
            distanceM / METERS_PER_KM / duration.toDouble(DurationUnit.HOURS)
        } else {
            Double.POSITIVE_INFINITY
        }

    /** Bearing from true north at [from], in `[0, 360)`. `null` if both points are the same. */
    public fun initialBearingDeg(
        from: LatLonE7,
        to: LatLonE7,
    ): Double? =
        if (from == to) null else normalizeDegrees(inverse(from, to)?.bearingDeg ?: sphericalBearingDeg(from, to))

    /** The point at [distanceM] metres from [from] along [bearingDeg]. */
    public fun destination(
        from: LatLonE7,
        bearingDeg: Double,
        distanceM: Double,
    ): LatLonE7 {
        require(bearingDeg.isFinite()) { "Bearing must be finite" }
        require(distanceM >= 0.0 && distanceM.isFinite()) { "Distance must be positive" }
        val alpha1 = bearingDeg.toRadians()
        val tanU1 = (1 - Wgs84.F) * tan(from.latitude.toRadians())
        val cosU1 = 1 / sqrt(1 + tanU1 * tanU1)
        val sinU1 = tanU1 * cosU1
        val sigma1 = atan2(tanU1, cos(alpha1))
        val sinAlpha = cosU1 * sin(alpha1)
        val cosSqAlpha = 1 - sinAlpha * sinAlpha
        val (a, b) = series(cosSqAlpha)

        var sigma = distanceM / (Wgs84.B * a)
        var iterations = 0
        do {
            val previous = sigma
            sigma = distanceM / (Wgs84.B * a) + deltaSigma(b, sin(sigma), cos(sigma), cos(2 * sigma1 + sigma))
        } while (abs(sigma - previous) > CONVERGENCE && ++iterations < MAX_ITERATIONS)

        val sinSigma = sin(sigma)
        val cosSigma = cos(sigma)
        val x = sinU1 * sinSigma - cosU1 * cosSigma * cos(alpha1)
        val latitude =
            atan2(
                sinU1 * cosSigma + cosU1 * sinSigma * cos(alpha1),
                (1 - Wgs84.F) * hypot(sinAlpha, x),
            )
        val lambda = atan2(sinSigma * sin(alpha1), cosU1 * cosSigma - sinU1 * sinSigma * cos(alpha1))
        val longitude =
            lambda - longitudeCorrection(sinAlpha, cosSqAlpha, sigma, cos(2 * sigma1 + sigma))
        return LatLonE7.ofDegrees(latitude.toDegrees(), normalizeLongitude(from.longitude + longitude.toDegrees()))
    }

    internal fun haversineM(
        from: LatLonE7,
        to: LatLonE7,
    ): Double {
        val sinLat = sin((to.latitude - from.latitude).toRadians() / 2)
        val sinLon = sin((to.longitude - from.longitude).toRadians() / 2)
        val h =
            sinLat * sinLat +
                cos(from.latitude.toRadians()) * cos(to.latitude.toRadians()) * sinLon * sinLon
        return 2 * Wgs84.MEAN_RADIUS * asin(min(1.0, sqrt(h)))
    }

    private fun sphericalBearingDeg(
        from: LatLonE7,
        to: LatLonE7,
    ): Double {
        val lat1 = from.latitude.toRadians()
        val lat2 = to.latitude.toRadians()
        val deltaLon = (to.longitude - from.longitude).toRadians()
        return atan2(
            sin(deltaLon) * cos(lat2),
            cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(deltaLon),
        ).toDegrees()
    }

    private class Inverse(
        val distanceM: Double,
        val bearingDeg: Double,
    )

    /** Vincenty's inverse formula, or `null` if it does not converge. */
    @Suppress("ReturnCount") // One exit per outcome of the iteration reads better than flags.
    private fun inverse(
        from: LatLonE7,
        to: LatLonE7,
    ): Inverse? {
        val deltaLon = normalizeLongitude(to.longitude - from.longitude).toRadians()
        val u1 = atan((1 - Wgs84.F) * tan(from.latitude.toRadians()))
        val u2 = atan((1 - Wgs84.F) * tan(to.latitude.toRadians()))
        val (sinU1, cosU1) = sin(u1) to cos(u1)
        val (sinU2, cosU2) = sin(u2) to cos(u2)

        var lambda = deltaLon
        repeat(MAX_ITERATIONS) {
            val east = cosU2 * sin(lambda)
            val north = cosU1 * sinU2 - sinU1 * cosU2 * cos(lambda)
            val sinSigma = hypot(east, north)
            // Different points that coincide on the sphere: the poles, seen from several longitudes.
            if (sinSigma == 0.0) return Inverse(0.0, 0.0)
            val cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cos(lambda)
            val sigma = atan2(sinSigma, cosSigma)
            val sinAlpha = cosU1 * cosU2 * sin(lambda) / sinSigma
            val cosSqAlpha = 1 - sinAlpha * sinAlpha
            // On the equator cosSqAlpha is 0, and so is the term that uses this value.
            val cos2SigmaM = if (cosSqAlpha == 0.0) 0.0 else cosSigma - 2 * sinU1 * sinU2 / cosSqAlpha
            val previous = lambda
            lambda = deltaLon + longitudeCorrection(sinAlpha, cosSqAlpha, sigma, cos2SigmaM)
            if (abs(lambda) > PI) return null
            if (abs(lambda - previous) < CONVERGENCE) {
                val (a, b) = series(cosSqAlpha)
                val distance = Wgs84.B * a * (sigma - deltaSigma(b, sinSigma, cosSigma, cos2SigmaM))
                return Inverse(distance, atan2(east, north).toDegrees())
            }
        }
        return null
    }

    /** Coefficients A and B of Vincenty's series. */
    private fun series(cosSqAlpha: Double): Pair<Double, Double> {
        val uSq = cosSqAlpha * (Wgs84.A.pow(2) - Wgs84.B.pow(2)) / Wgs84.B.pow(2)
        val a = 1 + uSq / 16384 * (4096 + uSq * (-768 + uSq * (320 - 175 * uSq)))
        val b = uSq / 1024 * (256 + uSq * (-128 + uSq * (74 - 47 * uSq)))
        return a to b
    }

    private fun deltaSigma(
        b: Double,
        sinSigma: Double,
        cosSigma: Double,
        cos2SigmaM: Double,
    ): Double {
        val cosSq = cos2SigmaM * cos2SigmaM
        val inner =
            cosSigma * (-1 + 2 * cosSq) -
                b / 6 * cos2SigmaM * (-3 + 4 * sinSigma * sinSigma) * (-3 + 4 * cosSq)
        return b * sinSigma * (cos2SigmaM + b / 4 * inner)
    }

    /** Difference between the longitude on the auxiliary sphere and on the ellipsoid. */
    private fun longitudeCorrection(
        sinAlpha: Double,
        cosSqAlpha: Double,
        sigma: Double,
        cos2SigmaM: Double,
    ): Double {
        val c = Wgs84.F / 16 * cosSqAlpha * (4 + Wgs84.F * (4 - 3 * cosSqAlpha))
        val inner = cos2SigmaM + c * cos(sigma) * (-1 + 2 * cos2SigmaM * cos2SigmaM)
        return (1 - c) * Wgs84.F * sinAlpha * (sigma + c * sin(sigma) * inner)
    }
}
