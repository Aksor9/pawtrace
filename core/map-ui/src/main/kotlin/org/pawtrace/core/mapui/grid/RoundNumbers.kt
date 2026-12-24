package org.pawtrace.core.mapui.grid

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** The series 1, 2, 5, 10, 20, 50… in which scales and grids are easy to read. */
internal object RoundNumbers {
    private const val TEN = 10.0
    private val MANTISSAS = listOf(1.0, 2.0, 5.0, TEN)

    /** The largest one that is not above [limit]. */
    fun atMost(limit: Double): Double = candidates(limit).last { it <= limit }

    /** The smallest one that is not below [limit]. */
    fun atLeast(limit: Double): Double = candidates(limit).first { it >= limit }

    private fun candidates(limit: Double): List<Double> {
        require(limit > 0.0 && limit.isFinite()) { "Expected a positive number" }
        val exponent = floor(log10(limit)).toInt()
        // Dividing gives exact decimals: 2 / 10 is 0.2, but 2 * 0.1 is not.
        return MANTISSAS.map { if (exponent >= 0) it * TEN.pow(exponent) else it / TEN.pow(-exponent) }
    }
}
