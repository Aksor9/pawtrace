package org.pawtrace.core.mapui.camera

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** The room that a movement of the camera leaves around what it shows, in pixels. */
internal class FitMargins(
    density: Density,
) {
    private val besideMarkers = with(density) { BESIDE_MARKERS.roundToPx() }
    private val belowMarkers = with(density) { BELOW_MARKERS.roundToPx() }
    private val aroundArea = with(density) { AROUND_AREA.roundToPx() }

    /**
     * From the edges of the map, in the order left, top, right and bottom. On a small map the margins shrink:
     * without any room left, MapLibre would show the whole world.
     *
     * @param padding what covers the map on each side.
     */
    fun around(
        move: CameraMove.Fit,
        padding: DoubleArray,
        width: Float,
        height: Float,
    ): IntArray {
        val (left, top, right, bottom) = padding.map { it.toInt() }
        val side = if (move.hasMarkers) besideMarkers else aroundArea
        val across = min(side, ((width - left - right) * MAX_PART).toInt())
        val above = min(side, ((height - top - bottom) * MAX_PART).toInt())
        val below = if (move.hasMarkers) min(belowMarkers, ((height - top - bottom) * MAX_PART).toInt()) else above
        return intArrayOf(left + across, top + above, right + across, bottom + below)
    }

    private companion object {
        /** Room for the markers, which are centred on their positions, and below them for their age and their name. */
        val BESIDE_MARKERS = 48.dp
        val BELOW_MARKERS = 72.dp
        val AROUND_AREA = 24.dp

        /** Of each side, so that at least half of the map is left. */
        const val MAX_PART = 0.25f
    }
}
