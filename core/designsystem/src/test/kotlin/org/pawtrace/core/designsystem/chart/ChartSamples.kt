package org.pawtrace.core.designsystem.chart

import kotlin.math.sin
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal object ChartSamples {
    val START = Instant.parse("2026-07-04T08:17:20Z")

    /** Three hours up and down, with a gap, and one position alone in the middle of it. */
    val climb: TimeSeries =
        run {
            val points =
                (0..180).map {
                    ChartPoint(
                        START + it.minutes,
                        1_550 + 48 * sin(it / 25.0) + 3 * sin(it / 2.0),
                    )
                }
            val lines = listOf(points.take(70), points.subList(85, 86), points.drop(100))
            val scale = ValueScale.of(points.map { it.value }, minSpan = 50.0, fromZero = false)
            TimeSeries(lines, scale, START..START + 3.hours)
        }
}
