package org.pawtrace.core.mapui.marker

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp

/** Square, so that nobody takes it for an animal. */
internal fun DrawScope.drawPlace(
    icon: Painter?,
    style: MarkerStyle,
) {
    val halo = HALO.toPx()
    val corner = CornerRadius(PLACE_CORNER.toPx())
    drawRoundRect(style.halo, cornerRadius = corner)
    drawRoundRect(
        style.ink,
        Offset(halo, halo),
        Size(size.width - 2 * halo, size.height - 2 * halo),
        cornerRadius = CornerRadius(corner.x - halo),
    )
    val side = PLACE_ICON.toPx()
    translate((size.width - side) / 2, (size.height - side) / 2) {
        icon?.run { draw(Size(side, side), colorFilter = ColorFilter.tint(style.halo)) }
    }
}

/** A diamond, smaller than everything that the user looks for. */
internal fun DrawScope.drawNode(style: MarkerStyle) {
    fun diamond(half: Float) =
        Path().apply {
            moveTo(center.x, center.y - half)
            lineTo(center.x + half, center.y)
            lineTo(center.x, center.y + half)
            lineTo(center.x - half, center.y)
            close()
        }
    val half = size.minDimension / 2
    drawPath(diamond(half), style.halo)
    drawPath(diamond(half - 2 * HALO.toPx()), style.ink)
    drawPath(diamond(half - 2 * NODE_RING.toPx() - HALO.toPx()), style.halo)
}

private val HALO = 2.dp
private val PLACE_CORNER = 8.dp
private val PLACE_ICON = 22.dp
private val NODE_RING = 3.dp
