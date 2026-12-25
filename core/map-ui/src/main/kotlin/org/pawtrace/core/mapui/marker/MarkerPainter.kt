package org.pawtrace.core.mapui.marker

import android.graphics.Bitmap
import android.util.DisplayMetrics
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.component.PlaceIcons
import org.pawtrace.core.designsystem.component.drawFreshness
import org.pawtrace.core.designsystem.theme.StatusColors
import org.pawtrace.core.designsystem.theme.SubjectInks
import org.pawtrace.core.domain.freshness.Freshness
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What the theme gives to the markers. */
@Immutable
internal data class MarkerStyle(
    val halo: Color,
    val ink: Color,
    val accent: Color,
    val inks: SubjectInks,
    val status: StatusColors,
    val initial: TextStyle,
    val name: TextStyle,
)

/**
 * Draws the pictures of the map (SDD §11.2). Every state has its own outline and badge, so that it can be
 * told without colours.
 */
internal class MarkerPainter(
    private val density: Density,
    private val text: TextMeasurer,
    private val style: MarkerStyle,
    private val icons: Map<String, Painter>,
    private val places: Map<String, Painter> = emptyMap(),
) {
    fun paint(image: MapImage): ImageBitmap =
        when (image) {
            is MapImage.OfSubject -> picture(MARKER_BOX) { drawSubject(image) }
            is MapImage.OfGroup -> picture(MARKER_BOX) { drawGroup(image.worst) }
            is MapImage.OfUser -> picture(USER_BOX) { drawUser(image.hasHeading) }
            is MapImage.OfPlace -> picture(PLACE_BOX) { drawPlace(places[PlaceIcons.of(image.iconKey).key], style) }
            is MapImage.OfNode -> picture(NODE_BOX) { drawNode(style) }
            is MapImage.OfName -> paintName(image.name)
        }

    private fun DrawScope.drawSubject(look: MapImage.OfSubject) {
        val radius = RADIUS.toPx()
        val isStale = look.freshness == Freshness.STALE
        if (look.isSelected) drawCircle(style.accent, radius + SELECTION.toPx())
        drawCircle(style.halo, radius + HALO.toPx())
        // A stale marker fades, and what is behind it is the halo, so that its letter is always readable.
        val fill = (if (isStale) look.color.copy(alpha = STALE_ALPHA) else look.color).compositeOver(style.halo)
        drawCircle(fill, radius)
        drawOutline(look.freshness, radius)
        drawFace(look, style.inks.over(fill))
        if (look.freshness != Freshness.LIVE) drawBadge(look.freshness)
    }

    private fun DrawScope.drawOutline(
        freshness: Freshness,
        radius: Float,
    ) {
        val width = (if (freshness == Freshness.LIVE) OUTLINE else THICK_OUTLINE).toPx()
        val period = (2 * PI * radius / DASHES).toFloat()
        val dashes = PathEffect.dashPathEffect(floatArrayOf(period * DASH, period * (1 - DASH)))
        val color = if (freshness == Freshness.LOST) style.status.lost else style.ink
        val effect = if (freshness == Freshness.DELAYED) dashes else null
        drawCircle(color, radius, style = Stroke(width, pathEffect = effect))
    }

    private fun DrawScope.drawFace(
        look: MapImage.OfSubject,
        color: Color,
    ) {
        val icon = icons[look.iconKey]
        if (icon == null) {
            drawCentered(look.initial, color)
        } else {
            val side = ICON.toPx()
            translate((size.width - side) / 2, (size.height - side) / 2) {
                with(icon) { draw(Size(side, side), colorFilter = ColorFilter.tint(color)) }
            }
        }
    }

    private fun DrawScope.drawCentered(
        letters: String,
        color: Color,
    ) {
        // It does not grow with the font of the system: it has to fit in the circle.
        val fixed = Density(density, fontScale = 1f)
        val layout = text.measure(letters, style.initial, maxLines = 1, density = fixed)
        val corner = Offset((size.width - layout.size.width) / 2, (size.height - layout.size.height) / 2)
        drawText(layout, color, corner)
    }

    private fun DrawScope.drawBadge(freshness: Freshness) {
        val side = BADGE.toPx()
        val center = Offset(size.width - side / 2, side / 2)
        drawCircle(style.halo, side / 2, center)
        val inner = side - 2 * HALO.toPx()
        translate(center.x - inner / 2, center.y - inner / 2) {
            CanvasDrawScope().draw(this, layoutDirection, drawContext.canvas, Size(inner, inner)) {
                drawFreshness(freshness, style.status.of(freshness))
            }
        }
    }

    /** The map writes the number of animals in the middle. */
    private fun DrawScope.drawGroup(worst: Freshness) {
        val radius = RADIUS.toPx()
        drawCircle(style.halo, radius + HALO.toPx())
        drawCircle(style.ink, radius)
        drawCircle(style.halo, radius - HALO.toPx(), style = Stroke(OUTLINE.toPx()))
        if (worst != Freshness.LIVE) drawBadge(worst)
    }

    /** Smaller than the animals and without a face. It points up: the map turns it. */
    private fun DrawScope.drawUser(hasHeading: Boolean) {
        if (hasHeading) {
            val beam = Brush.radialGradient(listOf(style.accent.copy(alpha = BEAM_ALPHA), Color.Transparent))
            drawArc(beam, startAngle = -90f - BEAM_ANGLE / 2, sweepAngle = BEAM_ANGLE, useCenter = true)
        }
        drawCircle(style.halo, USER_RADIUS.toPx() + HALO.toPx())
        drawCircle(style.accent, USER_RADIUS.toPx())
        drawCircle(style.halo, USER_CENTER.toPx())
    }

    private fun paintName(name: String): ImageBitmap {
        val halo = with(density) { NAME_HALO.toPx() }
        val width = with(density) { NAME_MAX_WIDTH.roundToPx() }
        val layout =
            text.measure(
                name,
                style.name,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = width),
                density = density,
            )
        val size = Size(layout.size.width + 2 * halo, layout.size.height.toFloat())
        return picture(size) {
            val corner = Offset(halo, 0f)
            drawText(layout, style.halo, corner, drawStyle = Stroke(2 * halo, join = StrokeJoin.Round))
            // The layout remembers the style of the line above.
            drawText(layout, style.ink, corner, drawStyle = Fill)
        }
    }

    private fun picture(
        side: Dp,
        draw: DrawScope.() -> Unit,
    ): ImageBitmap = picture(with(density) { Size(side.toPx(), side.toPx()) }, draw)

    private fun picture(
        size: Size,
        draw: DrawScope.() -> Unit,
    ): ImageBitmap = density.picture(size, draw)

    companion object {
        private val RADIUS = 18.dp
        private val HALO = 2.dp
        private val OUTLINE = 1.5.dp
        private val THICK_OUTLINE = 3.dp
        private val SELECTION = 6.dp
        private val ICON = 22.dp
        private val BADGE = 20.dp
        private val MARKER_BOX = 52.dp

        private val USER_BOX = 72.dp
        private val USER_RADIUS = 9.dp
        private val USER_CENTER = 3.dp
        private const val BEAM_ANGLE = 60f
        private const val BEAM_ALPHA = 0.6f

        private val PLACE_BOX = 34.dp
        private val NODE_BOX = 26.dp

        private val NAME_HALO = 2.dp
        private val NAME_MAX_WIDTH = 140.dp

        private const val STALE_ALPHA = 0.4f
        private const val DASHES = 10
        private const val DASH = 0.6f

        /** Where the texts under a marker start, from its centre. */
        const val TEXT_TOP_DP = 24
    }
}

internal fun Density.picture(
    size: Size,
    draw: DrawScope.() -> Unit,
): ImageBitmap {
    val bitmap = ImageBitmap(ceil(size.width).toInt(), ceil(size.height).toInt())
    CanvasDrawScope().draw(this, LayoutDirection.Ltr, Canvas(bitmap), size, draw)
    return bitmap
}

/** As the map wants it: it needs the density to know its size. */
internal fun ImageBitmap.forMap(density: Density): Bitmap =
    asAndroidBitmap().also { it.density = (density.density * DisplayMetrics.DENSITY_DEFAULT).roundToInt() }
