package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.format.freshnessText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.freshness.Freshness

/** The state of a position, with a shape, a text and a colour (SDD §11.2). */
@Composable
fun FreshnessBadge(
    freshness: Freshness,
    modifier: Modifier = Modifier,
) {
    val color = PawTraceTheme.status.of(freshness)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.XSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // It grows with the text next to it.
        FreshnessSymbol(freshness, color, size = SYMBOL_SIZE * LocalDensity.current.fontScale)
        Text(freshnessText(freshness), color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun FreshnessSymbol(
    freshness: Freshness,
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) = Canvas(modifier.size(size)) { drawFreshness(freshness, color) }

/**
 * Each state has its own shape, which can be told apart without colours: a full disc (live), a dashed clock
 * (delayed), a question mark (old), a ring around an exclamation mark (lost) and a dotted ring (no data).
 */
fun DrawScope.drawFreshness(
    freshness: Freshness,
    color: Color,
) {
    val line = size.minDimension * LINE
    when (freshness) {
        Freshness.LIVE -> {
            drawCircle(color, radius = size.minDimension * LIVE_RADIUS)
        }

        Freshness.DELAYED -> {
            drawRing(color, line, dash = DASH)
            drawHand(color, line, from = Offset(CENTER, CENTER), to = Offset(CENTER, CLOCK_HAND_TOP))
            drawHand(color, line, from = Offset(CENTER, CENTER), to = Offset(CLOCK_HAND_RIGHT, CENTER))
        }

        Freshness.STALE -> {
            drawRing(color, line)
            drawQuestionMark(color, line)
        }

        Freshness.LOST -> {
            drawRing(color, line)
            drawHand(color, line * MARK_WIDTH, from = Offset(CENTER, MARK_TOP), to = Offset(CENTER, MARK_BOTTOM))
            drawHand(color, line * MARK_WIDTH, from = Offset(CENTER, MARK_DOT), to = Offset(CENTER, MARK_DOT))
        }

        Freshness.NO_DATA -> {
            drawRing(color, line, dash = DOT)
        }
    }
}

private fun DrawScope.drawRing(
    color: Color,
    line: Float,
    dash: Float? = null,
) {
    val radius = (size.minDimension - line) / 2
    val effect =
        dash?.let {
            // A whole number of dashes, so that the ring closes well.
            val period = (2 * Math.PI * radius / DASHES).toFloat()
            PathEffect.dashPathEffect(floatArrayOf(period * it, period * (1 - it)))
        }
    drawCircle(color, radius, style = Stroke(line, pathEffect = effect))
}

private fun DrawScope.drawHand(
    color: Color,
    line: Float,
    from: Offset,
    to: Offset,
) {
    val scale = { point: Offset -> Offset(point.x * size.width, point.y * size.height) }
    drawLine(color, scale(from), scale(to), line, StrokeCap.Round)
}

private fun DrawScope.drawQuestionMark(
    color: Color,
    line: Float,
) {
    val at = { x: Float, y: Float -> Offset(x * size.width, y * size.height) }
    val hook =
        Path().apply {
            val arc = Rect(at(HOOK_LEFT, HOOK_TOP), at(1 - HOOK_LEFT, HOOK_TOP + 1 - 2 * HOOK_LEFT))
            arcTo(arc, startAngleDegrees = 180f, sweepAngleDegrees = 225f, forceMoveTo = true)
            at(CENTER, HOOK_BOTTOM).let { lineTo(it.x, it.y) }
        }
    drawPath(hook, color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawHand(color, line * DOT_WIDTH, from = Offset(CENTER, MARK_DOT), to = Offset(CENTER, MARK_DOT))
}

private val SYMBOL_SIZE = 20.dp

// Everything else is a fraction of the size.
private const val LINE = 0.12f
private const val LIVE_RADIUS = 0.42f
private const val CENTER = 0.5f
private const val CLOCK_HAND_TOP = 0.26f
private const val CLOCK_HAND_RIGHT = 0.68f
private const val MARK_WIDTH = 1.4f
private const val MARK_TOP = 0.3f
private const val MARK_BOTTOM = 0.52f
private const val MARK_DOT = 0.74f
private const val HOOK_LEFT = 0.36f
private const val HOOK_TOP = 0.25f
private const val HOOK_BOTTOM = 0.59f
private const val DOT_WIDTH = 1.3f
private const val DASHES = 8
private const val DASH = 0.65f
private const val DOT = 0.3f
