package org.pawtrace.feature.outings

import org.junit.Test
import org.pawtrace.core.designsystem.format.METERS_PER_FOOT
import org.pawtrace.core.designsystem.format.METERS_PER_MILE
import org.pawtrace.core.domain.range.HeardAt
import org.pawtrace.core.domain.range.RangeTest
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.range.RangeCharts
import org.pawtrace.feature.outings.range.RangePlace
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

/** The distances of the charts are easy to read in any units, and nothing is out of them. */
class RangeChartsTest {
    private fun heard(
        distanceM: Double,
        rssi: Int = -90,
        snr: Float? = 4f,
    ) = HeardAt(
        time = Samples.START + distanceM.minutes,
        collar = Samples.PLACE,
        user = Geodesy.destination(Samples.PLACE, 90.0, distanceM),
        distanceM = distanceM,
        rssi = rssi,
        snr = snr,
        level = 0.5f,
    )

    private fun chartsOf(
        vararg distancesM: Double,
        units: Units = Units.METRIC,
    ) = assertNotNull(RangeCharts.of(RangeTest(distancesM.map { heard(it) }), units))

    @Test
    fun `the axis goes a bit further than the farthest position, with round numbers`() {
        assertEquals(listOf(0.0, 20.0, 40.0, 60.0, 80.0, 100.0), chartsOf(12.0).rssi.marksM)
        assertEquals(listOf(0.0, 500.0, 1_000.0, 1_500.0), chartsOf(1_240.0).rssi.marksM)
        // What is just at the end would be out of the last band.
        assertEquals(listOf(0.0, 500.0, 1_000.0, 1_500.0, 2_000.0, 2_500.0), chartsOf(2_000.0).rssi.marksM)
        val feet = chartsOf(200.0, units = Units.IMPERIAL).rssi.marksM
        assertEquals(listOf(0, 200, 400, 600, 800), feet.map { Math.round(it / METERS_PER_FOOT).toInt() })
        val miles = chartsOf(3_000.0, units = Units.IMPERIAL).rssi.marksM
        assertEquals(listOf(0.0, 0.5, 1.0, 1.5, 2.0), miles.map { it / METERS_PER_MILE })
    }

    @Test
    fun `the line breaks where nothing was heard`() {
        val charts = chartsOf(10.0, 240.0, 260.0, 930.0, 990.0)
        assertEquals(listOf(0.0, 200.0, 800.0), charts.bands.map { it.fromM })
        assertEquals(
            listOf(listOf(100.0, 300.0), listOf(900.0)),
            charts.rssi.usual.map {
                it.map { at ->
                    at.distanceM
                }
            },
        )
        assertEquals(5, charts.rssi.dots.size)
    }

    @Test
    fun `without the ratio over the noise there is no chart of it, and without anything there is none`() {
        assertNull(assertNotNull(RangeCharts.of(RangeTest(listOf(heard(20.0, snr = null))), Units.METRIC)).snr)
        assertNull(RangeCharts.of(RangeTest(repeated = 3), Units.METRIC))
    }

    @Test
    fun `the map starts with the places of who moved`() {
        val test = RangeTest(listOf(heard(0.0), heard(300.0)))
        assertEquals(RangePlace.USER, RangePlace.mostUseful(test))
        val other = RangeTest(test.heard.map { it.copy(collar = it.user, user = it.collar) })
        assertEquals(RangePlace.COLLAR, RangePlace.mostUseful(other))
        assertEquals(RangePlace.COLLAR, RangePlace.mostUseful(RangeTest()))
    }
}
