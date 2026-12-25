package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.format.clockDirectionText

/**
 * Where to look, for who holds the phone. It grows with the font.
 *
 * @param bearingDeg from the top of the screen, clockwise.
 * @param isFrozen it does not follow the phone now, so it is only an outline.
 */
@Composable
fun BearingArrow(
    bearingDeg: Float,
    modifier: Modifier = Modifier,
    size: Dp = ARROW_SIZE,
    isFrozen: Boolean = false,
) {
    val description = clockDirectionText(bearingDeg)
    val color = if (isFrozen) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .size(size * LocalDensity.current.fontScale)
            .rotate(bearingDeg)
            .semantics { contentDescription = description },
    ) {
        val arrow =
            Path().apply {
                moveTo(this@Canvas.size.width * 0.5f, this@Canvas.size.height * 0.06f)
                lineTo(this@Canvas.size.width * 0.86f, this@Canvas.size.height * 0.92f)
                lineTo(this@Canvas.size.width * 0.5f, this@Canvas.size.height * 0.72f)
                lineTo(this@Canvas.size.width * 0.14f, this@Canvas.size.height * 0.92f)
                close()
            }
        drawPath(arrow, color, style = if (isFrozen) Stroke(OUTLINE.toPx()) else Fill)
    }
}

private val ARROW_SIZE = 20.dp
private val OUTLINE = 3.dp
