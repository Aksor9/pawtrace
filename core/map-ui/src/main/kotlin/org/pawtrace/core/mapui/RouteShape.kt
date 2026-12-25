package org.pawtrace.core.mapui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.mapui.camera.GeoBounds
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.model.LatLonE7
import kotlin.math.cos

/** The [lines] with the north up and nothing else, so nobody can know where they are. */
@Composable
fun RouteShape(
    lines: List<TrackLine>,
    description: String,
    modifier: Modifier = Modifier,
    width: Dp = 3.dp,
    margin: Dp = 24.dp,
) {
    val shown = lines.map { it to PawTraceTheme.subjectColor(it.color) }
    val sheet = remember(lines) { GeoBounds.of(lines.flatMap { it.points })?.let(::Sheet) }
    Canvas(modifier.clearAndSetSemantics { contentDescription = description }) {
        if (sheet == null) return@Canvas
        shown.forEach { (line, color) ->
            val path = Path()
            sheet.place(line.points, size, margin.toPx()).forEachIndexed { index, (x, y) ->
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = strokeOf(line, width.toPx()))
        }
    }
}

private fun strokeOf(
    line: TrackLine,
    width: Float,
): Stroke {
    // Round ends make each dash longer.
    val dashes = if (line.isGap) PathEffect.dashPathEffect(floatArrayOf(width, width * 2)) else null
    val thickness = if (line.isGap) width / 2 else width
    return Stroke(thickness, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dashes)
}

/** Puts an area of the Earth on the screen, as large as it fits. */
internal class Sheet(
    private val bounds: GeoBounds,
) {
    /** A degree of longitude is shorter the farther it is from the equator. */
    private val narrowing = cos(Math.toRadians((bounds.south + bounds.north) / 2))
    private val width = (bounds.east - bounds.west) * narrowing
    private val height = bounds.north - bounds.south

    fun place(
        points: List<LatLonE7>,
        size: Size,
        margin: Float,
    ): List<Offset> {
        val across = (size.width - 2 * margin) / width
        val down = (size.height - 2 * margin) / height
        // Without any width or height, the other one says it. Without both, everything is in the middle.
        val scale = minOf(across, down).takeIf { it.isFinite() } ?: 0.0
        return points.map { point ->
            val east = point.longitude.let { if (it < bounds.west) it + GeoBounds.TURN else it } - bounds.west
            val x = (east * narrowing - width / 2) * scale
            val y = (bounds.south + height / 2 - point.latitude) * scale
            Offset(size.width / 2 + x.toFloat(), size.height / 2 + y.toFloat())
        }
    }
}
