package org.pawtrace.feature.outings

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.range.HeardAt
import org.pawtrace.core.domain.range.RangeTest
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.range.Bands
import org.pawtrace.feature.outings.range.RangeCharts
import org.pawtrace.feature.outings.range.RangeOf
import org.pawtrace.feature.outings.range.RangeScreen
import org.pawtrace.feature.outings.range.RangeUiState
import kotlin.math.log10
import kotlin.math.sin
import kotlin.time.Duration.Companion.minutes

class RangeScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val nala = Samples.subject("Nala")
    private val bimba = Samples.subject("Bimba")
    private val outing = Outing(OutingId("1"), "Ordesa", Samples.START, subjects = setOf(nala.id, bimba.id))

    private fun captureRange(
        name: String,
        state: RangeUiState,
    ) = capture(name) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            RangeScreen(state, {}, {}, Modifier.height(1_200.dp))
        }
    }

    /** Two hours away and back, with a part behind a hill where nothing was heard. */
    private val heard =
        List(120) { minute ->
            val distance = 40 + 1_900 * sin(Math.PI * minute / 120)
            val rssi = -48 - 24 * log10(distance) + 7 * sin(minute * 1.7)
            HeardAt(
                time = Samples.START + minute.minutes,
                collar = Samples.PLACE,
                user = Geodesy.destination(Samples.PLACE, 60.0, distance),
                distanceM = distance,
                rssi = rssi.toInt(),
                snr = ((rssi + 118) / 3).toFloat(),
                level = 0.5f,
            )
        }.filter { it.distanceM !in 1_000.0..1_400.0 }

    private fun contentOf(
        test: RangeTest,
        units: Units = Units.METRIC,
    ): RangeUiState {
        val animals = listOf(RangeOf(nala, test, RangeCharts.of(test, units)), RangeOf(bimba, RangeTest(), null))
        return RangeUiState.Content(outing, animals, units)
    }

    @Test
    fun loading() = captureRange("range-loading", RangeUiState.Loading)

    @Test
    fun empty() = captureRange("range-empty", RangeUiState.Empty)

    @Test
    fun range() = captureRange("range", contentOf(RangeTest(heard, repeated = 4, unknown = 1)))

    @Test
    fun table() {
        val charts = checkNotNull(RangeCharts.of(RangeTest(heard), Units.METRIC))
        capture("range-table") { Bands(charts.bands, Units.METRIC) }
    }

    @Test
    fun miles() = captureRange("range-miles", contentOf(RangeTest(heard), Units.IMPERIAL))

    @Test
    fun nothingHeard() = captureRange("range-nothing", contentOf(RangeTest(repeated = 12)))
}
