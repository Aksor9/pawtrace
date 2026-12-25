package org.pawtrace.feature.outings.walk

import androidx.compose.runtime.Immutable
import org.pawtrace.core.designsystem.chart.ChartPoint
import org.pawtrace.core.designsystem.chart.TimeSeries
import org.pawtrace.core.designsystem.chart.ValueScale
import org.pawtrace.core.designsystem.format.METERS_PER_FOOT
import org.pawtrace.core.designsystem.format.METERS_PER_KILOMETER
import org.pawtrace.core.designsystem.format.METERS_PER_MILE
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.activity.RoutePoint
import org.pawtrace.core.domain.settings.Units
import kotlin.time.Duration.Companion.milliseconds

/** What the charts of a route show. In all of them, the same moments. */
@Immutable
data class WalkCharts(
    /** Enough of them for the width of a screen, with the highest and the lowest values. */
    val legs: List<List<RoutePoint>>,
    /** In metres or feet. `null` if nobody knows it. */
    val altitude: TimeSeries?,
    /** In km/h or mph. `null` if nobody knows it. */
    val speed: TimeSeries?,
) {
    val points: List<RoutePoint> = legs.flatten()

    companion object {
        fun of(
            route: ActivityRoute,
            units: Units,
        ): WalkCharts {
            val legs = route.thinned()
            val isMetric = units == Units.METRIC
            val feet = if (isMetric) 1.0 else METERS_PER_FOOT
            val miles = if (isMetric) 1.0 else METERS_PER_MILE / METERS_PER_KILOMETER
            return WalkCharts(
                legs,
                legs.seriesOf(MIN_CLIMB, fromZero = false) { point -> point.altitudeM?.let { it / feet } },
                legs.seriesOf(MIN_SPEED, fromZero = true) { point -> point.speedKmh?.let { it / miles } },
            )
        }

        private fun List<List<RoutePoint>>.seriesOf(
            minSpan: Double,
            fromZero: Boolean,
            valueOf: (RoutePoint) -> Double?,
        ): TimeSeries? {
            val lines = map { leg -> leg.mapNotNull { point -> valueOf(point)?.let { ChartPoint(point.time, it) } } }
            val known = lines.filter { it.isNotEmpty() }
            if (known.isEmpty()) return null
            val scale = ValueScale.of(known.flatten().map { it.value }, minSpan, fromZero)
            return TimeSeries(known, scale, first().first().time..last().last().time)
        }

        /** What is flat should look flat. In the units of the user. */
        private const val MIN_CLIMB = 50.0
        private const val MIN_SPEED = 5.0
    }
}

/**
 * Ten hours have thousands of points, and a phone is a few hundred wide. Of each part of the time, only those that
 * change the shape of the charts are left. The ends of each leg always are.
 */
internal fun ActivityRoute.thinned(parts: Int = PARTS): List<List<RoutePoint>> {
    val start = points.firstOrNull()?.time ?: return emptyList()
    // Never zero, although all the positions are of the same moment.
    val part = maxOf((points.last().time - start) / parts, 1.milliseconds)
    return legs.map { leg ->
        val groups = leg.groupBy { ((it.time - start) / part).toInt() }.values
        val kept = groups.flatMap { it.extremes() } + leg.first() + leg.last()
        kept.distinct().sortedBy { it.time }
    }
}

private fun List<RoutePoint>.extremes(): List<RoutePoint> {
    val altitudes = filter { it.altitudeM != null }
    val speeds = filter { it.speedKmh != null }
    return listOfNotNull(
        altitudes.minByOrNull { it.altitudeM ?: 0.0 },
        altitudes.maxByOrNull { it.altitudeM ?: 0.0 },
        speeds.minByOrNull { it.speedKmh ?: 0.0 },
        speeds.maxByOrNull { it.speedKmh ?: 0.0 },
    )
}

private const val PARTS = 120
