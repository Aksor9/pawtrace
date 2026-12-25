package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Coordinates as text that other tools can read: the format never depends on the language of the
 * phone, so that a copied position can be pasted anywhere (RF-MAP-09).
 */
public object CoordinateFormatter {
    private const val HUNDREDTHS_PER_DEGREE = 360_000L
    private const val HUNDREDTHS_PER_MINUTE = 6_000L

    /** For example `42.695500, 0.852000`. */
    public fun decimal(position: LatLonE7): String =
        String.format(Locale.ROOT, "%.6f, %.6f", position.latitude, position.longitude)

    /** For example `42°41'43.80"N 0°51'07.20"E`. With a single decimal, the error could be larger than 1 m. */
    public fun dms(position: LatLonE7): String =
        dms(position.latitude, 'N', 'S') + " " + dms(position.longitude, 'E', 'W')

    /** For example `31T 324054 4729238`, or `null` near the poles. Metres are truncated, as on paper maps. */
    public fun utm(position: LatLonE7): String? =
        Utm.fromLatLon(position)?.let {
            "${it.zone}${it.band} ${floor(it.easting).toLong()} ${floor(it.northing).toLong()}"
        }

    private fun dms(
        degrees: Double,
        positive: Char,
        negative: Char,
    ): String {
        // Rounding the total first avoids results such as 59.996" -> 60.00".
        val hundredths = (abs(degrees) * HUNDREDTHS_PER_DEGREE).roundToLong()
        val seconds = hundredths % HUNDREDTHS_PER_MINUTE
        return String.format(
            Locale.ROOT,
            "%d°%02d'%02d.%02d\"%c",
            hundredths / HUNDREDTHS_PER_DEGREE,
            hundredths % HUNDREDTHS_PER_DEGREE / HUNDREDTHS_PER_MINUTE,
            seconds / 100,
            seconds % 100,
            if (degrees < 0) negative else positive,
        )
    }
}
