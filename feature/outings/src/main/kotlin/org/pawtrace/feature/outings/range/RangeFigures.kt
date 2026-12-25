package org.pawtrace.feature.outings.range

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import org.pawtrace.core.designsystem.chart.DistanceChart
import org.pawtrace.core.designsystem.component.OneOf
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.range.RangeBand
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.mapui.content.SignalDot
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.walk.Headline
import kotlin.math.roundToInt
import org.pawtrace.core.designsystem.R as DesignR

/** What the dots of the map are. */
@Composable
internal fun Legend(
    place: RangePlace,
    color: Color,
    onChoose: (RangePlace) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    OneOf(
        RangePlace.entries,
        place,
        { stringResource(if (it == RangePlace.COLLAR) R.string.range_place_collar else R.string.range_place_user) },
        onChoose,
    )
    val shown = PawTraceTheme.subjectColor(color)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
        Sample(shown, SignalDot.WEAK_RADIUS, stringResource(DesignR.string.signal_weak))
        Sample(shown, SignalDot.STRONG_RADIUS, stringResource(DesignR.string.signal_strong))
    }
}

@Composable
private fun Sample(
    color: Color,
    radius: Dp,
    text: String,
) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(radius * 2).background(color, CircleShape))
    Text(text)
}

@Composable
internal fun Charts(
    charts: RangeCharts,
    color: Color,
    units: Units,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val shown = PawTraceTheme.subjectColor(color)
    val heard = charts.bands.flatMap { it.heard }
    val strengths = heard.map { it.rssi }
    Headline(stringResource(R.string.range_rssi), rangeOf(rssiText(strengths.min()), rssiText(strengths.max())))
    DistanceChart(charts.rssi, shown, units, stringResource(R.string.range_rssi_chart))
    if (charts.snr != null) {
        val ratios = heard.mapNotNull { it.snr?.toDouble() }
        Headline(stringResource(R.string.range_snr), rangeOf(snrText(ratios.min()), snrText(ratios.max())))
        DistanceChart(charts.snr, shown, units, stringResource(R.string.range_snr_chart))
    }
    Text(stringResource(R.string.range_chart_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The same as the lines of the charts, for those who do not see them. */
@Composable
internal fun Bands(
    bands: List<RangeBand>,
    units: Units,
) = Column {
    Text(
        stringResource(R.string.range_table),
        Modifier.padding(bottom = Spacing.Small).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    val titles =
        listOf(
            R.string.range_table_distance,
            R.string.range_table_heard,
            R.string.range_table_rssi,
            R.string.range_table_snr,
        )
    Cells(titles.map { stringResource(it) }, FontWeight.Bold)
    bands.forEach { band ->
        HorizontalDivider()
        val from = distanceText(band.fromM, units)
        Cells(
            listOf(
                rangeOf(from, distanceText(band.untilM, units)),
                "${band.heard.size}",
                rssiText(band.rssi.roundToInt()),
                band.snr?.let { snrText(it) }.orEmpty(),
            ),
        )
    }
}

@Composable
private fun Cells(
    texts: List<String>,
    weight: FontWeight? = null,
) = Row(
    Modifier.fillMaxWidth().padding(vertical = Spacing.Small).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(Spacing.Small),
) {
    texts.forEachIndexed { index, text ->
        Text(
            text,
            Modifier.weight(WIDTHS[index]),
            fontWeight = weight,
            textAlign = if (index == 0) TextAlign.Start else TextAlign.End,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun rangeOf(
    from: String,
    until: String,
) = stringResource(R.string.range_band, from, until)

@Composable
private fun rssiText(dbm: Int) = stringResource(R.string.range_rssi_value, dbm)

@Composable
private fun snrText(db: Double): String =
    stringResource(R.string.range_snr_value, "%.1f".format(LocalConfiguration.current.locales[0], db))

/** Two distances need more room than a number. */
private val WIDTHS = listOf(1.6f, 0.8f, 1.1f, 1f)
