package org.pawtrace.core.designsystem.chart

import androidx.compose.runtime.Immutable
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** From which value to which one a chart goes, and every how much there is a line. All of them are round numbers. */
@Immutable
data class ValueScale(
    val low: Double,
    val high: Double,
    val step: Double,
) {
    /** How many the values of the lines need. */
    internal val decimals: Int get() = -floor(log10(step)).toInt().coerceAtMost(0)

    companion object {
        /**
         * @param minSpan what is so flat should look flat: the chart shows at least this.
         * @param fromZero `false` if the difference between the values matters more than how large they are.
         * @param steps how many lines there are at most.
         */
        fun of(
            values: Collection<Double>,
            minSpan: Double,
            fromZero: Boolean,
            steps: Int = STEPS,
        ): ValueScale {
            require(minSpan > 0) { "A chart has to show something" }
            val lowest = if (fromZero) 0.0 else values.minOrNull() ?: 0.0
            val highest = maxOf(values.maxOrNull() ?: 0.0, lowest)
            val missing = (minSpan - (highest - lowest)).coerceAtLeast(0.0)
            val from = if (fromZero) lowest else lowest - missing / 2
            val to = if (fromZero) highest + missing else highest + missing / 2
            val step = roundUp((to - from) / steps)
            return ValueScale(floor(from / step) * step, ceil(to / step) * step, step)
        }

        private fun roundUp(value: Double): Double {
            val magnitude = 10.0.pow(floor(log10(value)))
            return ROUND.first { it * magnitude >= value } * magnitude
        }

        private const val STEPS = 3
        private val ROUND = listOf(1.0, 2.0, 5.0, 10.0)
    }
}
