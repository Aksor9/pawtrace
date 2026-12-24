package org.pawtrace.core.geo

/** The WGS84 ellipsoid. */
internal object Wgs84 {
    const val A: Double = 6_378_137.0
    const val F: Double = 1 / 298.257223563
    const val B: Double = A * (1 - F)
    const val MEAN_RADIUS: Double = 6_371_008.8
}
