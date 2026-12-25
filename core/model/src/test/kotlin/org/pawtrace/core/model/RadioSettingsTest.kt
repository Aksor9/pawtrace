package org.pawtrace.core.model

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals
import kotlin.time.DurationUnit

class RadioSettingsTest {
    /**
     * The expected times come from `sx126x_get_lora_time_on_air_numerator`, of the driver that Semtech publishes
     * (github.com/Lora-net/sx126x_driver), with the preamble of 16 symbols of Meshtastic, an explicit header and
     * CRC. The parameters of each preset are those of `modemPresetToParams`, in its firmware.
     */
    @ParameterizedTest(name = "{0} with {4} bytes")
    @CsvSource(
        "SHORT_TURBO,   500,   7, 5,  16, 14.912",
        "SHORT_TURBO,   500,   7, 5,  64, 31.552",
        "SHORT_FAST,    250,   7, 5,  42, 47.744",
        "SHORT_FAST,    250,   7, 5, 255, 203.904",
        "MEDIUM_SLOW,   250,  10, 5,  16, 197.632",
        "MEDIUM_SLOW,   250,  10, 5,  64, 381.952",
        "LONG_FAST,     250,  11, 5,  16, 354.304",
        "LONG_FAST,     250,  11, 5,  42, 559.104",
        "LONG_FAST,     250,  11, 5,  64, 722.944",
        "LONG_FAST,     250,  11, 5, 255, 2156.544",
        "LONG_MODERATE, 125,  11, 8,  42, 1773.568",
        "LONG_MODERATE, 125,  11, 8,  64, 2428.928",
        "LONG_SLOW,     125,  12, 8,  16, 1974.272",
        "LONG_SLOW,     125,  12, 8,  64, 4333.568",
        "LONG_SLOW,     125,  12, 8, 255, 14295.040",
        "NARROW_SLOW,   62.5,  8, 6,  64, 533.504",
    )
    fun `the airtime is that of Semtech`(
        preset: String,
        bandwidthKhz: Double,
        spreadingFactor: Int,
        codingRate: Int,
        bytes: Int,
        expectedMs: Double,
    ) {
        val airtime = RadioSettings(bandwidthKhz, spreadingFactor, codingRate).airtimeOf(bytes, preambleSymbols = 16)
        assertEquals(expectedMs, airtime.toDouble(DurationUnit.MILLISECONDS), absoluteTolerance = 0.001, preset)
    }
}
