package org.pawtrace.feature.offlinemaps.download

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.geo.boundsAround
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.feature.offlinemaps.R

/** How the user says what area they want (SDD §12.5). */
internal enum class AreaShape {
    RECTANGLE,
    SCREEN,
    CIRCLE,
}

/** What is marked over the map. The map moves under it. */
@Stable
internal class AreaPickerState(
    shape: AreaShape = AreaShape.RECTANGLE,
    frame: Rect = START,
    radiusKm: Int? = null,
) {
    var shape by mutableStateOf(shape)

    /** The rectangle, as a part of the map: from 0 to 1. */
    var frame by mutableStateOf(frame)
        private set

    /** `null` until the user changes the usual one. */
    var radiusKm by mutableStateOf(radiusKm)

    /** The marked area, or `null` if the map has no size yet. */
    fun areaIn(
        viewport: MapViewport,
        size: DpSize,
        radiusM: Double,
    ): BoundingBox? {
        if (size.width <= 0.dp || size.height <= 0.dp) return null
        val marked = if (shape == AreaShape.SCREEN) WHOLE else frame
        return if (shape == AreaShape.CIRCLE) {
            boundsAround(viewport.center, radiusM)
        } else {
            viewport.areaWithin(
                left = (marked.left - HALF) * size.width.value,
                top = (marked.top - HALF) * size.height.value,
                right = (marked.right - HALF) * size.width.value,
                bottom = (marked.bottom - HALF) * size.height.value,
            )
        }
    }

    /** Moves one [corner] of the rectangle, without turning it inside out. Both are parts of the map. */
    fun drag(
        corner: Corner,
        by: Offset,
    ) {
        frame =
            with(frame) {
                Rect(
                    left = if (corner.isLeft) (left + by.x).coerceIn(0f, right - MIN_SIDE) else left,
                    top = if (corner.isTop) (top + by.y).coerceIn(0f, bottom - MIN_SIDE) else top,
                    right = if (corner.isLeft) right else (right + by.x).coerceIn(left + MIN_SIDE, 1f),
                    bottom = if (corner.isTop) bottom else (bottom + by.y).coerceIn(top + MIN_SIDE, 1f),
                )
            }
    }

    /** Makes the rectangle bigger, or smaller if [by] is negative. */
    fun grow(by: Float) = Corner.entries.forEach { drag(it, it.outwards * by) }

    companion object {
        private const val HALF = 0.5f
        private const val SIDES = 4
        private const val MIN_SIDE = 0.2f
        private val WHOLE = Rect(0f, 0f, 1f, 1f)
        private val START = Rect(0.12f, 0.12f, 0.88f, 0.88f)

        val Saver: Saver<AreaPickerState, Any> =
            listSaver(
                save = { with(it.frame) { listOf(it.shape.name, it.radiusKm, left, top, right, bottom) } },
                restore = { values ->
                    val (left, top, right, bottom) = values.takeLast(SIDES).map { it as Float }
                    val shape = AreaShape.valueOf(values[0] as String)
                    AreaPickerState(shape, Rect(left, top, right, bottom), values[1] as Int?)
                },
            )
    }
}

@Composable
internal fun rememberAreaPickerState(): AreaPickerState =
    rememberSaveable(saver = AreaPickerState.Saver) { AreaPickerState() }

internal enum class Corner(
    val isLeft: Boolean,
    val isTop: Boolean,
) {
    TOP_LEFT(true, true),
    TOP_RIGHT(false, true),
    BOTTOM_LEFT(true, false),
    BOTTOM_RIGHT(false, false),
    ;

    val outwards: Offset = Offset(if (isLeft) -1f else 1f, if (isTop) -1f else 1f)

    fun of(rect: Rect): Offset = Offset(if (isLeft) rect.left else rect.right, if (isTop) rect.top else rect.bottom)
}

/**
 * Darkens what is out of the marked area, and lets the user drag its corners. The rest of the gestures are for
 * the map that is behind.
 *
 * @param size of the map.
 * @param description of the area, for a screen reader.
 */
@Composable
internal fun AreaMark(
    state: AreaPickerState,
    radiusDp: Double,
    description: String,
) {
    if (state.shape == AreaShape.SCREEN) return
    val bigger = stringResource(R.string.download_bigger)
    val smaller = stringResource(R.string.download_smaller)
    val shade = MaterialTheme.colorScheme.scrim.copy(alpha = SHADE)
    val line = MaterialTheme.colorScheme.primary
    val isCircle = state.shape == AreaShape.CIRCLE
    Canvas(
        Modifier.fillMaxSize().semantics {
            contentDescription = description
            if (!isCircle) {
                customActions =
                    listOf(
                        CustomAccessibilityAction(bigger) { true.also { state.grow(STEP) } },
                        CustomAccessibilityAction(smaller) { true.also { state.grow(-STEP) } },
                    )
            }
        },
    ) {
        val hole = if (isCircle) Rect(center, radiusDp.dp.toPx()) else state.frame.scaledTo(this.size)
        val mark = Path().apply { if (isCircle) addOval(hole) else addRect(hole) }
        val rest =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, this@Canvas.size))
                addPath(mark)
            }
        drawPath(rest, shade)
        drawPath(mark, line, style = Stroke(LINE.toPx()))
    }
}

/** The corners of the rectangle, to change it. Nothing can be over them. */
@Composable
internal fun AreaCorners(
    state: AreaPickerState,
    size: DpSize,
) {
    if (state.shape == AreaShape.RECTANGLE) Corner.entries.forEach { Handle(it, state, size) }
}

/** The part of a corner that the finger can take is bigger than what it sees. */
@Composable
private fun Handle(
    corner: Corner,
    state: AreaPickerState,
    size: DpSize,
) {
    val place = corner.of(state.frame)
    val color = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier
            .offset(size.width * place.x - TouchTarget.Critical / 2, size.height * place.y - TouchTarget.Critical / 2)
            .size(TouchTarget.Critical)
            .pointerInput(corner, size) {
                detectDragGestures { change, moved ->
                    change.consume()
                    state.drag(corner, Offset(moved.x / size.width.toPx(), moved.y / size.height.toPx()))
                }
            },
    ) { drawCircle(color, HANDLE.toPx()) }
}

private fun Rect.scaledTo(size: Size) =
    Rect(left * size.width, top * size.height, right * size.width, bottom * size.height)

private const val SHADE = 0.4f
private const val STEP = 0.05f
private val LINE = 3.dp
private val HANDLE = 10.dp
