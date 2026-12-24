package org.pawtrace.core.geo

import kotlin.math.PI

internal fun Double.toRadians(): Double = this * PI / 180

internal fun Double.toDegrees(): Double = this * 180 / PI

/** An angle in `[0, 360)`. */
internal fun normalizeDegrees(degrees: Double): Double = degrees.mod(360.0)

/** A longitude in `[-180, 180)`. */
internal fun normalizeLongitude(degrees: Double): Double = (degrees + 180).mod(360.0) - 180
