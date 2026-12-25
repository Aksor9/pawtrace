package org.pawtrace.core.mapui.marker

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.MapPalette
import org.pawtrace.core.mapui.style.PlaceIcon

/** The pictures of the base map, by the name that the style gives them. They follow the theme. */
@Composable
internal fun rememberPlacePictures(palette: MapPalette): Map<String, Bitmap> {
    val density = LocalDensity.current
    val icons = PlaceIcon.entries.associateWith { icon -> icon.drawable?.let { painterResource(it) } }
    return remember(density, palette) {
        val painter = PlacePainter(density, palette.labels)
        icons.entries.associate { (icon, drawable) -> icon.id to painter.paint(icon, drawable).forMap(density) }
    }
}

/** Smaller than the animals, so that nobody takes one for the other. */
internal class PlacePainter(
    private val density: Density,
    private val colors: MapPalette.Labels,
) {
    fun paint(
        icon: PlaceIcon,
        drawable: Painter?,
    ): ImageBitmap {
        val side = with(density) { BOX.toPx() }
        return density.picture(Size(side, side)) {
            if (drawable == null) drawSummit() else drawIcon(icon, drawable)
        }
    }

    private fun DrawScope.drawSummit() {
        val height = SUMMIT.toPx()
        val top = (size.height - height) / 2
        val triangle =
            Path().apply {
                moveTo(center.x, top)
                lineTo(center.x + height / 2, top + height)
                lineTo(center.x - height / 2, top + height)
                close()
            }
        drawPath(triangle, colors.halo, style = Stroke(2 * HALO.toPx(), join = StrokeJoin.Round))
        drawPath(triangle, colors.ink)
    }

    private fun DrawScope.drawIcon(
        icon: PlaceIcon,
        drawable: Painter,
    ) {
        val color = if (icon == PlaceIcon.SPRING) colors.water else colors.ink
        drawCircle(color)
        drawCircle(colors.halo, size.minDimension / 2 - EDGE.toPx())
        val side = ICON.toPx()
        translate((size.width - side) / 2, (size.height - side) / 2) {
            with(drawable) { draw(Size(side, side), colorFilter = ColorFilter.tint(color)) }
        }
    }

    private companion object {
        val BOX = 18.dp
        val ICON = 13.dp
        val EDGE = 1.dp
        val SUMMIT = 10.dp
        val HALO = 1.5.dp
    }
}
