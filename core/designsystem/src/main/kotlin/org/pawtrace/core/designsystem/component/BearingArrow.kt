package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Path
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
 */
@Composable
fun BearingArrow(
    bearingDeg: Float,
    modifier: Modifier = Modifier,
    size: Dp = ARROW_SIZE,
) {
    val description = clockDirectionText(bearingDeg)
    val color = MaterialTheme.colorScheme.primary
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
        drawPath(arrow, color)
    }
}

private val ARROW_SIZE = 20.dp
