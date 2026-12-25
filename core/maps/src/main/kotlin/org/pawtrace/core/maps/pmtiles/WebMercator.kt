package org.pawtrace.core.maps.pmtiles

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.tan

/** The projection of web maps, as fractions of the width of the world. It does not reach the poles. */
internal object WebMercator {
    private const val DEGREES = 360
    private const val CENTRE = 0.5

    /** From the antimeridian to the east. */
    fun xOf(longitude: Double): Double = longitude / DEGREES + CENTRE

    /** From the north to the south. */
    fun yOf(latitude: Double): Double = CENTRE - asinh(tan(Math.toRadians(latitude))) / (2 * PI)
}
