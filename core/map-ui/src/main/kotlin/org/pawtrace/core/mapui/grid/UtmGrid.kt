package org.pawtrace.core.mapui.grid

import org.pawtrace.core.geo.Utm
import org.pawtrace.core.geo.UtmCoordinate
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.model.LatLonE7
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

/** One line of the grid. */
internal data class GridLine(
    val points: List<LatLonE7>,
    /** Its kilometre in the UTM grid, as on paper maps. Lines between kilometres do not have it. */
    val label: String?,
    /** Thicker, to count squares in groups. */
    val isMain: Boolean,
)

/**
 * The part of the UTM grid around a place: the same squares as on topographic maps. It covers more than
 * the screen, so that it is not computed again with each movement.
 */
internal class UtmGrid private constructor(
    private val center: UtmCoordinate,
    private val stepM: Int,
    private val radiusM: Double,
) {
    /** Whether the grid is still good for what the screen shows now. */
    fun covers(viewport: MapViewport): Boolean {
        val now = Utm.fromLatLon(viewport.center)
        return now != null &&
            stepFor(viewport) == stepM &&
            now.zone == center.zone &&
            now.isNorthern == center.isNorthern &&
            abs(now.easting - center.easting) + viewport.radiusM <= radiusM &&
            abs(now.northing - center.northing) + viewport.radiusM <= radiusM
    }

    fun lines(): List<GridLine> =
        multiplesAround(center.easting).map { easting ->
            line(easting) { offset -> center.copy(easting = easting, northing = center.northing + offset) }
        } +
            multiplesAround(center.northing).map { northing ->
                line(northing) { offset -> center.copy(easting = center.easting + offset, northing = northing) }
            }

    private fun multiplesAround(coordinate: Double): List<Double> {
        val first = ceil((coordinate - radiusM) / stepM) * stepM
        return generateSequence(first) { it + stepM }.takeWhile { it <= coordinate + radiusM }.toList()
    }

    /** Straight in UTM, so almost, but not quite, straight on the screen. */
    private fun line(
        coordinate: Double,
        pointAt: (offset: Double) -> UtmCoordinate,
    ): GridLine {
        val meters = coordinate.roundToLong()
        return GridLine(
            points = (-SEGMENTS..SEGMENTS).map { Utm.toLatLon(pointAt(radiusM * it / SEGMENTS)) },
            label = if (meters % METERS_PER_KM == 0L) (meters / METERS_PER_KM).toString() else null,
            isMain = meters % mainStepM == 0L,
        )
    }

    /** The next power of ten, for example 1 km for squares of 100 m or 200 m. */
    private val mainStepM: Long
        get() = maxOf(METERS_PER_KM, "1".padEnd(stepM.toString().length + 1, '0').toLong())

    companion object {
        private const val METERS_PER_KM = 1000L

        private const val SEGMENTS = 4

        /** Smaller squares would fill the screen with lines. */
        private const val MIN_SQUARE_DP = 72
        private const val MIN_STEP_M = 10.0

        /** With larger squares, the zones of UTM would show. */
        private const val MAX_STEP_M = 100_000
        private const val MARGIN = 2.0

        /** `null` where a grid makes no sense: near the poles and when half a continent is on the screen. */
        fun around(viewport: MapViewport): UtmGrid? {
            val center = Utm.fromLatLon(viewport.center)
            val step = stepFor(viewport)
            return if (center == null || step > MAX_STEP_M) null else UtmGrid(center, step, viewport.radiusM * MARGIN)
        }

        private fun stepFor(viewport: MapViewport): Int =
            RoundNumbers.atLeast(maxOf(MIN_STEP_M, viewport.metersPerDp * MIN_SQUARE_DP)).toInt()
    }
}
