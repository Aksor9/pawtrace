package org.pawtrace.core.domain.search

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.Telemetry
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class BatteryTrendTest {
    private val settings = AppSettings.DEFAULT

    /** A report every quarter of an hour. */
    private fun reports(vararg percents: Int) =
        percents.mapIndexed { index, percent ->
            Telemetry(Samples.NODE, Samples.START + (15 * index).minutes, batteryPct = percent)
        }

    @Test
    fun `it goes down as fast as the reports say`() {
        val trend = assertNotNull(batteryTrend(reports(90, 89, 88, 87, 86, 85, 84, 83, 82), battery = null, settings))
        assertEquals(82.0, trend.levelPct)
        assertEquals(4.0, trend.pctPerHour, absoluteTolerance = 1e-9)
    }

    @Test
    fun `one strange report changes little`() {
        val trend = assertNotNull(batteryTrend(reports(90, 89, 88, 87, 80, 85, 84, 83, 82), battery = null, settings))
        assertEquals(4.0, trend.pctPerHour, absoluteTolerance = 0.5)
    }

    @Test
    fun `what happened while it was charging does not count`() {
        val trend = assertNotNull(batteryTrend(reports(40, 60, 80, 100, 100, 99, 98, 97, 96), battery = null, settings))
        assertEquals(4.0, trend.pctPerHour, absoluteTolerance = 1e-9)
        assertNull(batteryTrend(reports(40, 60, 80, 100), battery = null, settings), "It is charging")
    }

    @Test
    fun `nobody knows it too early, or with a battery that does not move`() {
        assertNull(batteryTrend(emptyList(), battery = null, settings))
        assertNull(batteryTrend(reports(90, 88, 86), battery = null, settings))
        assertNull(batteryTrend(reports(90, 90, 90, 90, 90, 90), battery = null, settings))
        val withoutBattery = Telemetry(Samples.NODE, Samples.START, channelUtilizationPct = 3f)
        assertNull(batteryTrend(listOf(withoutBattery), battery = null, settings))
    }

    @Test
    fun `the voltage says more than the percentage`() =
        runTest {
            val battery = JsonHardwareRegistry().capabilitiesOf("TRACKER_T1000_E").getOrNull()?.battery
            // Halfway between 90 and 80 %, and between 80 and 70 %. The collar rounds.
            val voltages = listOf(3.9995f, 3.98f, 3.96f, 3.94f, 3.921f)
            val history =
                voltages.mapIndexed { index, volts ->
                    Telemetry(Samples.NODE, Samples.START + (30 * index).minutes, batteryPct = 80, voltage = volts)
                }
            val trend = assertNotNull(batteryTrend(history, battery, settings))
            assertEquals(75.0, trend.levelPct, absoluteTolerance = 0.01)
            assertEquals(5.0, trend.pctPerHour, absoluteTolerance = 0.3)
        }

    @Test
    fun `out of the curve it is full or empty`() =
        runTest {
            val battery = JsonHardwareRegistry().capabilitiesOf("TRACKER_T1000_E").getOrNull()?.battery
            val history =
                listOf(4.3f, 3.0f).mapIndexed { index, volts ->
                    Telemetry(Samples.NODE, Samples.START + (60 * index).minutes, voltage = volts)
                }
            assertEquals(BatteryTrend(levelPct = 0.0, pctPerHour = 100.0), batteryTrend(history, battery, settings))
        }
}
