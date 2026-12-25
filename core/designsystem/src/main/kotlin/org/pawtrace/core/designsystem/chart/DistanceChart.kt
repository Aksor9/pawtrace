package org.pawtrace.core.designsystem.chart

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.decoration.Decoration
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.domain.settings.Units
import kotlin.math.roundToInt

/** What was measured so far away. */
@Immutable
data class DistancePoint(
    val distanceM: Double,
    val value: Double,
)

/** What a [DistanceChart] shows. */
@Immutable
data class DistanceSeries(
    /** All of them. */
    val dots: List<DistancePoint>,
    /**
     * The usual value at some distances, in order. From the end of a line to the start of the next one nothing was
     * measured, so there is no line.
     */
    val usual: List<List<DistancePoint>>,
    val scale: ValueScale,
    /** The distances with a text below the chart. The chart ends at the last one. */
    val marksM: List<Double>,
)

/**
 * How a value changes with the distance. Each dot alone says little, so a line goes through the usual values.
 *
 * @param description the values that matter, for those who do not see the chart.
 */
@Composable
fun DistanceChart(
    series: DistanceSeries,
    color: Color,
    units: Units,
    description: String,
    modifier: Modifier = Modifier,
) {
    val model = remember(series) { series.toModel() }
    val texts = series.marksM.associate { it.roundToInt() to distanceText(it, units) }
    val chart =
        rememberCartesianChart(
            rememberUsual(series, color),
            startAxis = rememberValueAxis(series.scale),
            bottomAxis = rememberBarAxis(texts),
            decorations = listOf(remember(series, color) { Dots(series.dots, color.copy(alpha = DOT_ALPHA)) }),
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

private fun DistanceSeries.toModel() =
    CartesianChartModel(
        LineCartesianLayerModel.build {
            usual.forEach { line -> series(line.map { it.distanceM }, line.map { it.value }) }
        },
    )

@Composable
private fun rememberUsual(
    series: DistanceSeries,
    color: Color,
): LineCartesianLayer {
    val ring = MaterialTheme.colorScheme.surface
    val point = rememberShapeComponent(Fill(color), CircleShape, strokeFill = Fill(ring), strokeThickness = RING_WIDTH)
    val line =
        LineCartesianLayer.rememberLine(
            fill = remember(color) { LineCartesianLayer.LineFill.single(Fill(color)) },
            stroke = LineCartesianLayer.LineStroke.Continuous(LINE_WIDTH),
            areaFill = null,
            pointProvider =
                remember(point) {
                    LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(point, POINT_SIZE))
                },
        )
    return rememberLineCartesianLayer(
        lineProvider = remember(line) { LineCartesianLayer.LineProvider.series(line) },
        rangeProvider =
            remember(series) {
                // Its text is only given enough room if the chart ends just there.
                val end =
                    series.marksM
                        .last()
                        .roundToInt()
                        .toDouble()
                CartesianLayerRangeProvider.fixed(0.0, end, series.scale.low, series.scale.high)
            },
    )
}

/** A line of Vico has only one value at each distance, and here there can be many. */
private class Dots(
    private val points: List<DistancePoint>,
    private val color: Color,
) : Decoration {
    override fun drawUnderLayers(context: CartesianDrawingContext) {
        val bounds = context.layerBounds
        val values = context.ranges.getYRange(null)
        with(context.mutableDrawScope) {
            points.forEach { (distance, value) ->
                val across = bounds.width * ((distance - context.ranges.minX) / context.ranges.xLength).toFloat()
                val down = bounds.height * ((value - values.minY) / values.length).toFloat()
                drawCircle(color, DOT_RADIUS.toPx(), Offset(bounds.left + across, bounds.bottom - down))
            }
        }
    }
}

private const val DOT_ALPHA = 0.4f
private val DOT_RADIUS = 3.dp
private val POINT_SIZE = 10.dp
private val RING_WIDTH = 2.dp
private val LINE_WIDTH = 2.dp
private val CHART_HEIGHT = 160.dp
