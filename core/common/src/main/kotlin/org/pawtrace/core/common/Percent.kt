package org.pawtrace.core.common

import kotlin.math.roundToInt
import kotlin.time.Duration

private const val WHOLE = 100

/** Which percentage of the [whole] it is, from 0 to 100. Of nothing it is all. */
public fun Duration.asPercentOf(whole: Duration): Int =
    if (whole.isPositive()) (this / whole * WHOLE).roundToInt().coerceIn(0, WHOLE) else WHOLE

/** This percentage of [value]: 10 of 300 is 30. */
public fun Int.percentOf(value: Double): Double = value * this / WHOLE
