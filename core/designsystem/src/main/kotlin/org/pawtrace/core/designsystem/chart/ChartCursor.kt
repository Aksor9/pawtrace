package org.pawtrace.core.designsystem.chart

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.decoration.Decoration
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.marker.Interaction
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Point
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import kotlin.math.abs
import kotlin.math.max

/** The marker of Vico goes away with the finger, so the chart draws its own. */
@Composable
internal fun rememberNoMarker(): CartesianMarker = remember { object : CartesianMarker {} }

/** Says which point is the nearest one to a finger that touches the chart, or that moves from side to side. */
@Composable
internal fun rememberTouchController(onTouch: (x: Double) -> Unit): CartesianMarkerController {
    val latest by rememberUpdatedState(onTouch)
    val slop = LocalViewConfiguration.current.touchSlop
    return remember(slop) { TouchController(slop) { latest(it) } }
}

/** A finger that goes up or down moves the screen, and not the cursor. */
private class TouchController(
    private val slop: Float,
    private val onTouch: (x: Double) -> Unit,
) : CartesianMarkerController {
    /** Where the finger is since it touched the chart, until it is clear where it goes. */
    private var start: Point? = null
    private var isAcross = false

    override val acceptsLongPress = false

    override fun shouldShowMarker(
        interaction: Interaction,
        targets: List<CartesianMarker.Target>,
    ): Boolean {
        if (interaction is Interaction.Press || interaction is Interaction.Release) {
            start = (interaction as? Interaction.Press)?.point
            isAcross = false
        }
        if (interaction is Interaction.Move) start?.let { decide(from = it, to = interaction.point) }
        val isTouch = interaction is Interaction.Tap || (interaction is Interaction.Move && isAcross)
        if (isTouch) targets.firstOrNull()?.let { onTouch(it.x) }
        return false
    }

    private fun decide(
        from: Point,
        to: Point,
    ) {
        val across = abs(to.x - from.x)
        val down = abs(to.y - from.y)
        if (max(across, down) < slop) return
        isAcross = across > down
        start = null
    }
}

/** A line from top to bottom, and the point of the chart where it is. */
@Composable
internal fun rememberCrosshair(
    color: Color,
    point: () -> Pair<Double, Double>?,
): Decoration {
    val latest by rememberUpdatedState(point)
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val ring = MaterialTheme.colorScheme.surface
    return remember(color, line, ring) { Crosshair(color, line, ring) { latest() } }
}

private class Crosshair(
    private val color: Color,
    private val line: Color,
    private val ring: Color,
    private val point: () -> Pair<Double, Double>?,
) : Decoration {
    override fun drawOverLayers(context: CartesianDrawingContext) {
        val (x, y) = point() ?: return
        val bounds = context.layerBounds
        val values = context.ranges.getYRange(null)
        val across = bounds.left + bounds.width * ((x - context.ranges.minX) / context.ranges.xLength).toFloat()
        val down = bounds.bottom - bounds.height * ((y - values.minY) / values.length).toFloat()
        with(context.mutableDrawScope) {
            drawLine(line, Offset(across, bounds.top), Offset(across, bounds.bottom), LINE_WIDTH.toPx())
            drawCircle(ring, (POINT_RADIUS + RING_WIDTH).toPx(), Offset(across, down))
            drawCircle(color, POINT_RADIUS.toPx(), Offset(across, down))
        }
    }
}

/** A value between two gaps has no line, so it would not be seen. */
@Composable
internal fun rememberLonePoints(
    lines: List<List<ChartPoint>>,
    color: Color,
): LineCartesianLayer.PointProvider {
    val dot = rememberShapeComponent(Fill(color), CircleShape)
    return remember(lines, dot) { LonePoints(lines, LineCartesianLayer.Point(dot, LONE_POINT_SIZE)) }
}

private class LonePoints(
    private val lines: List<List<ChartPoint>>,
    private val point: LineCartesianLayer.Point,
) : LineCartesianLayer.PointProvider {
    override fun getPoint(
        entry: LineCartesianLayerModel.Entry,
        extraStore: ExtraStore,
    ) = point.takeIf { lines[entry.seriesIndex].size == 1 }

    override fun getLargestPoint(extraStore: ExtraStore) = point
}

private val LINE_WIDTH = 1.dp
private val POINT_RADIUS = 5.dp
private val RING_WIDTH = 2.dp
private val LONE_POINT_SIZE = 4.dp
