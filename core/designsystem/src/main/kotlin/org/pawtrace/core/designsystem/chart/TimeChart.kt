package org.pawtrace.core.designsystem.chart

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@Immutable
data class ChartPoint(
    val time: Instant,
    val value: Double,
)

/** What a chart shows. */
@Immutable
data class TimeSeries(
    /**
     * In order, and none is empty. From the end of one to the start of the next one nobody knows the value, so there
     * is no line.
     */
    val lines: List<List<ChartPoint>>,
    val scale: ValueScale,
    /** Two charts with the same one can be compared. */
    val period: ClosedRange<Instant>,
)

/**
 * A value that changes with the time. A finger moves the [cursor], and so does whoever calls it: several charts and
 * a map can show the same moment.
 *
 * @param description the values that matter, for those who do not see the chart.
 * @param cursor the point to mark. It is only read while the chart is drawn.
 */
@Composable
fun TimeChart(
    series: TimeSeries,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    cursor: () -> ChartPoint? = { null },
    onCursor: (Instant) -> Unit = {},
) {
    val start = series.period.start
    val model = remember(series) { series.toModel() }
    if (model == null) return
    val chart =
        rememberCartesianChart(
            rememberLines(series, color),
            startAxis = rememberValueAxis(series.scale),
            bottomAxis = rememberTimeAxis(start),
            // Vico only listens to the fingers if there is one.
            marker = rememberNoMarker(),
            markerController = rememberTouchController { onCursor(start + it.seconds) },
            decorations = listOf(rememberCrosshair(color) { cursor()?.run { time.after(start) to value } }),
            getXStep = { _, _, _ -> 1.0 },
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

/** Vico counts from the start, in whole seconds. `null` if there is nothing to show. */
private fun TimeSeries.toModel(): CartesianChartModel? {
    if (lines.isEmpty() || period.start >= period.endInclusive) return null
    return CartesianChartModel(
        LineCartesianLayerModel.build {
            lines.forEach { line ->
                val points = line.associate { it.time.after(period.start) to it.value }
                series(points.keys, points.values)
            }
        },
    )
}

private fun Instant.after(start: Instant): Double = (this - start).inWholeSeconds.toDouble()

@Composable
private fun rememberLines(
    series: TimeSeries,
    color: Color,
): LineCartesianLayer {
    val (scale, period) = series.run { scale to period }
    val line =
        LineCartesianLayer.rememberLine(
            fill = remember(color) { LineCartesianLayer.LineFill.single(Fill(color)) },
            stroke = LineCartesianLayer.LineStroke.Continuous(LINE_WIDTH),
            areaFill = remember(color) { LineCartesianLayer.AreaFill.single(Fill(color.copy(alpha = AREA_ALPHA))) },
            pointProvider = rememberLonePoints(series.lines, color),
        )
    return rememberLineCartesianLayer(
        lineProvider = remember(line) { LineCartesianLayer.LineProvider.series(line) },
        rangeProvider =
            remember(scale, period) {
                CartesianLayerRangeProvider.fixed(0.0, period.endInclusive.after(period.start), scale.low, scale.high)
            },
    )
}

private const val AREA_ALPHA = 0.1f
private val LINE_WIDTH = 2.dp
private val CHART_HEIGHT = 128.dp
