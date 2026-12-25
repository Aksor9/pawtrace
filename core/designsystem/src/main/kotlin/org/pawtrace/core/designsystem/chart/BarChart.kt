package org.pawtrace.core.designsystem.chart

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import kotlin.math.roundToInt

/**
 * How much of something there was in each period. A finger chooses one of them, and so does whoever calls it.
 *
 * @param bars two at least.
 * @param chosen the index of the one whose numbers are on the screen.
 * @param description the values that matter, for those who do not see the chart.
 */
@Composable
fun BarChart(
    bars: List<Bar>,
    scale: ValueScale,
    chosen: Int,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    onChoose: (Int) -> Unit = {},
) {
    val model =
        remember(bars) { CartesianChartModel(ColumnCartesianLayerModel.build { series(bars.map { it.value }) }) }
    val labels = remember(bars) { bars.withIndex().mapNotNull { (at, bar) -> bar.label?.let { at to it } }.toMap() }
    val ranges = remember(scale) { CartesianLayerRangeProvider.fixed(minY = scale.low, maxY = scale.high) }
    val chart =
        rememberCartesianChart(
            rememberColumnCartesianLayer(rememberColumns(color, chosen), rangeProvider = ranges),
            startAxis = rememberValueAxis(scale),
            bottomAxis = if (labels.isEmpty()) null else rememberBarAxis(labels),
            // Vico only listens to the fingers if there is one.
            marker = rememberNoMarker(),
            markerController = rememberTouchController { onChoose(it.roundToInt()) },
        )
    CartesianChartHost(
        chart,
        model,
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        rememberVicoScrollState(scrollEnabled = false),
        rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content),
        CHART_HEIGHT,
    )
}

/** The others are there to compare. */
@Composable
private fun rememberColumns(
    color: Color,
    chosen: Int,
): ColumnCartesianLayer.ColumnProvider {
    val shape = RoundedCornerShape(topStart = ROUND, topEnd = ROUND)
    val main = rememberLineComponent(Fill(color), BAR_WIDTH, shape)
    val other = rememberLineComponent(Fill(color.copy(alpha = OTHER_ALPHA)), BAR_WIDTH, shape)
    return remember(main, other, chosen) { Columns(main, other, chosen) }
}

private class Columns(
    private val main: LineComponent,
    private val other: LineComponent,
    private val chosen: Int,
) : ColumnCartesianLayer.ColumnProvider {
    override fun getColumn(
        entry: ColumnCartesianLayerModel.Entry,
        extraStore: ExtraStore,
    ) = if (entry.x.roundToInt() == chosen) main else other

    override fun getWidestSeriesColumn(
        seriesKey: Any,
        seriesIndex: Int,
        extraStore: ExtraStore,
    ) = main
}

private const val OTHER_ALPHA = 0.4f
private val BAR_WIDTH = 16.dp
private val ROUND = 4.dp
private val CHART_HEIGHT = 144.dp
