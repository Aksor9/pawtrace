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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing

/** The charge of a node. When it is low it says it with a mark too, and not only with the colour. */
@Composable
fun BatteryBadge(
    percent: Int,
    isLow: Boolean,
    modifier: Modifier = Modifier,
) {
    val template = if (isLow) R.string.battery_low_description else R.string.battery_description
    val description = stringResource(template, percent)
    val color = if (isLow) PawTraceTheme.status.lost else MaterialTheme.colorScheme.onSurfaceVariant
    val scale = LocalDensity.current.fontScale
    Row(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Spacing.XSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLow) Text(LOW_BATTERY_MARK, color = color, style = MaterialTheme.typography.labelLarge)
        Canvas(Modifier.size(BATTERY_WIDTH * scale, BATTERY_HEIGHT * scale)) { drawBattery(color, percent) }
        Text(
            stringResource(R.string.battery_percent, percent),
            color = color,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private fun DrawScope.drawBattery(
    color: Color,
    percent: Int,
) {
    val line = 1.5.dp.toPx()
    val tip = Size(line, size.height / 3)
    val body = Size(size.width - tip.width, size.height)
    val outline = Rect(Offset.Zero, body).deflate(line / 2)
    drawRoundRect(color, outline.topLeft, outline.size, CornerRadius(2 * line), Stroke(line))
    drawRect(color, Offset(body.width, tip.height), tip)
    val inside = Rect(Offset.Zero, body).deflate(2 * line)
    drawRect(color, inside.topLeft, Size(inside.width * percent / FULL_BATTERY, inside.height))
}

private val BATTERY_WIDTH = 22.dp
private val BATTERY_HEIGHT = 12.dp
private const val FULL_BATTERY = 100
private const val LOW_BATTERY_MARK = "!"
