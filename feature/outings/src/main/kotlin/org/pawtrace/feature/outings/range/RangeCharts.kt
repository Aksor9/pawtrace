package org.pawtrace.feature.outings.range

import androidx.compose.runtime.Immutable
import org.pawtrace.core.designsystem.chart.DistancePoint
import org.pawtrace.core.designsystem.chart.DistanceSeries
import org.pawtrace.core.designsystem.chart.ValueScale
import org.pawtrace.core.designsystem.format.METERS_PER_FOOT
import org.pawtrace.core.designsystem.format.METERS_PER_MILE
import org.pawtrace.core.domain.range.HeardAt
import org.pawtrace.core.domain.range.RangeBand
import org.pawtrace.core.domain.range.RangeTest
import org.pawtrace.core.domain.settings.Units
import kotlin.math.roundToInt

/** The same distances for the two charts and for the table. */
@Immutable
data class RangeCharts(
    val bands: List<RangeBand>,
    val rssi: DistanceSeries,
    /** `null` if no packet said it. */
    val snr: DistanceSeries?,
) {
    companion object {
        /** `null` if nothing was heard. */
        fun of(
            test: RangeTest,
            units: Units,
        ): RangeCharts? {
            val farthestM = test.farthest?.distanceM ?: return null
            val (unitM, least) = axisUnit(farthestM, units)
            // What was heard at a line belongs to the band that starts there.
            val scale = ValueScale.of(listOf((farthestM + 1) / unitM), least, fromZero = true, steps = BANDS)
            val bands = test.bands(scale.step * unitM)
            val marks = List((scale.high / scale.step).roundToInt() + 1) { it * scale.step * unitM }
            return RangeCharts(
                bands,
                checkNotNull(seriesOf(test.heard, bands, marks, MIN_RSSI, { it.rssi.toDouble() }) { it.rssi }),
                seriesOf(test.heard, bands, marks, MIN_SNR, { it.snr?.toDouble() }) { it.snr },
            )
        }

        /** So that the texts of the axis are round numbers, and the shortest axis that makes sense. */
        private fun axisUnit(
            farthestM: Double,
            units: Units,
        ) = when {
            units == Units.METRIC -> 1.0 to MIN_METERS
            farthestM < MAX_FEET * METERS_PER_FOOT -> METERS_PER_FOOT to MIN_FEET
            else -> METERS_PER_MILE to MIN_MILES
        }

        private fun seriesOf(
            heard: List<HeardAt>,
            bands: List<RangeBand>,
            marksM: List<Double>,
            minSpan: Double,
            valueOf: (HeardAt) -> Double?,
            usualOf: (RangeBand) -> Double?,
        ): DistanceSeries? {
            val dots = heard.mapNotNull { one -> valueOf(one)?.let { DistancePoint(one.distanceM, it) } }
            if (dots.isEmpty()) return null
            val known = bands.mapNotNull { band -> usualOf(band)?.let { band to it } }
            return DistanceSeries(
                dots,
                known.unbroken().map { line ->
                    line.map { (band, value) -> DistancePoint((band.fromM + band.untilM) / 2, value) }
                },
                ValueScale.of(dots.map { it.value }, minSpan, fromZero = false),
                marksM,
            )
        }

        /** The bands that touch each other go together. */
        private fun List<Pair<RangeBand, Double>>.unbroken(): List<List<Pair<RangeBand, Double>>> =
            fold(emptyList()) { lines, next ->
                val last = lines.lastOrNull()
                if (last != null && last.last().first.touches(next.first)) {
                    lines.dropLast(1) + listOf(last + next)
                } else {
                    lines + listOf(listOf(next))
                }
            }

        private fun RangeBand.touches(next: RangeBand) = next.fromM - untilM < (untilM - fromM) / 2

        private const val BANDS = 5
        private const val MIN_METERS = 100.0
        private const val MIN_FEET = 300.0
        private const val MIN_MILES = 0.5
        private const val MAX_FEET = 999

        /** In decibels. What is flat should look flat. */
        private const val MIN_RSSI = 20.0
        private const val MIN_SNR = 10.0
    }
}
