package org.pawtrace.core.mapui.camera

import androidx.compose.runtime.Immutable
import org.pawtrace.core.model.LatLonE7
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow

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

    private companion object {
        /** Of the sphere of the Mercator projection. */
        const val EQUATOR_M = 40_075_016.686

        /** Side of the world at zoom 0. */
        const val TILE_DP = 512
    }
}
