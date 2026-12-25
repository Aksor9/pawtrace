package org.pawtrace.feature.outings

import org.junit.Test
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.activity.RoutePoint
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.walk.WalkCharts
import org.pawtrace.feature.outings.walk.thinned
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** What the charts leave out does not change what they say. */
class WalkChartsTest {
    private fun point(
        second: Int,
        altitudeM: Double? = 1_500.0,
        speedKmh: Double? = 3.0,
    ) = RoutePoint(Samples.START + second.seconds, Samples.PLACE, distanceM = second * 0.8, altitudeM, speedKmh)

    /** Ten hours with a position every 5 seconds, a peak and a run. */
    private val long =
        ActivityRoute(
            listOf(
                List(3_600) { point(it * 5, altitudeM = if (it == 1_777) 1_812.0 else 1_500.0 + it % 7) },
                List(3_000) { point(21_000 + it * 5, speedKmh = if (it == 2_222) 38.5 else 3.0 + it % 3) },
            ),
        )

    @Test
    fun `there are enough points for a phone, and the extremes are among them`() {
        val legs = long.thinned()
        assertEquals(2, legs.size)
        assertTrue(legs.sumOf { it.size } in 200..500, "${legs.map { it.size }}")
        val points = legs.flatten()
        assertEquals(1_812.0, points.maxOf { it.altitudeM ?: 0.0 })
        assertEquals(1_500.0, points.minOf { it.altitudeM ?: 0.0 })
        assertEquals(38.5, points.maxOf { it.speedKmh ?: 0.0 })
        assertEquals(points.map { it.time }.sorted().distinct(), points.map { it.time })
        // The gaps are where they were.
        assertEquals(long.legs.map { it.first() to it.last() }, legs.map { it.first() to it.last() })
    }

    @Test
    fun `the charts use the units of the user and the same moments`() {
        val metric = WalkCharts.of(long, Units.METRIC)
        val imperial = WalkCharts.of(long, Units.IMPERIAL)
        val period = Samples.START..Samples.START + 10.hours - 5.seconds
        listOf(metric.altitude, metric.speed, imperial.altitude, imperial.speed).forEach {
            assertEquals(period, assertNotNull(it).period)
            assertEquals(2, it.lines.size)
        }

        fun top(charts: WalkCharts) =
            listOf(charts.altitude, charts.speed).map { series ->
                assertNotNull(series).lines.flatten().maxOf { it.value }
            }
        assertEquals(listOf(1_812.0, 38.5), top(metric))
        val (feet, mph) = top(imperial)
        assertEquals(5_944.9, feet, absoluteTolerance = 0.1)
        assertEquals(23.9, mph, absoluteTolerance = 0.1)
        assertEquals(metric.points, imperial.points)
    }

    @Test
    fun `what nobody knows has no chart`() {
        val route = ActivityRoute(listOf(listOf(point(0, altitudeM = null), point(60, altitudeM = null))))
        val charts = WalkCharts.of(route, Units.METRIC)
        assertNull(charts.altitude)
        assertNotNull(charts.speed)
        val empty = WalkCharts.of(ActivityRoute(emptyList()), Units.METRIC)
        assertEquals(emptyList(), empty.points)
        assertNull(empty.speed)
    }

    @Test
    fun `positions of the same moment are left as they are`() {
        val route = ActivityRoute(listOf(listOf(point(0))))
        assertEquals(route.legs, route.thinned())
    }
}
