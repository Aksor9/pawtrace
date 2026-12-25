package org.pawtrace.core.mapui.camera

import androidx.compose.runtime.Immutable
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/** The part of the world that the screen shows. */
@Immutable
data class MapViewport(
    val center: LatLonE7,
    val zoom: Double,
    /** Direction of the top of the screen, clockwise from the north. */
    val bearingDeg: Double = 0.0,
    val widthDp: Float = 0f,
    val heightDp: Float = 0f,
) {
    /** Scale at the centre: the Mercator projection has a different one at each latitude. */
    val metersPerDp: Double
        get() = EQUATOR_M * cos(Math.toRadians(center.latitude)) / (TILE_DP * 2.0.pow(zoom))

    /** A distance from the centre that is out of the screen, whatever the direction. */
    val radiusM: Double
        get() = hypot(widthDp, heightDp) * metersPerDp

    /**
     * What is inside a rectangle of the screen, whose sides are in dp from the centre. The north has to be up:
     * the rectangle would be a different shape in a map that is turned.
     */
    fun areaWithin(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): BoundingBox {
        val worldDp = TILE_DP * 2.0.pow(zoom)
        val middle = Mercator.yOf(center.latitude)
        val south = Mercator.latitudeAt(middle + bottom / worldDp)
        val north = Mercator.latitudeAt(middle + top / worldDp)
        val isWholeTurn = (right - left) / worldDp >= 1
        val west = if (isWholeTurn) -HALF_TURN else longitudeAt(left / worldDp)
        val east = if (isWholeTurn) HALF_TURN else longitudeAt(right / worldDp)
        return BoundingBox(LatLonE7.ofDegrees(south, west), LatLonE7.ofDegrees(north, east))
    }

    private fun longitudeAt(turns: Double): Double =
        (center.longitude + turns * 2 * HALF_TURN + HALF_TURN).mod(2 * HALF_TURN) - HALF_TURN

    private companion object {
        const val HALF_TURN = 180.0

        /** Of the sphere of the Mercator projection. */
        const val EQUATOR_M = 40_075_016.686

        /** Side of the world at zoom 0. */
        const val TILE_DP = 512
    }
}

/** The vertical projection of the maps of the web, from 0 in the north to 1 in the south. */
private object Mercator {
    fun yOf(latitude: Double): Double {
        val radians = Math.toRadians(latitude.coerceIn(-BoundingBox.MAX_LATITUDE, BoundingBox.MAX_LATITUDE))
        return (1 - asinh(tan(radians)) / PI) / 2
    }

    /** Outside the map there is nothing more to see than its edge. */
    fun latitudeAt(y: Double): Double = Math.toDegrees(atan(sinh(PI * (1 - 2 * y.coerceIn(0.0, 1.0)))))
}
