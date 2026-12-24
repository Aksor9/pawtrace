package org.pawtrace.core.mapui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import kotlin.math.abs
import kotlin.math.cos

/** Those of the [regions] that have something to show where the [camera] looks. */
@Composable
fun rememberOpenMaps(
    camera: MapCameraState,
    regions: List<OfflineRegion>,
): List<OfflineRegion> {
    val latest by rememberUpdatedState(regions)
    var open by remember(camera) { mutableStateOf(emptyList<OfflineRegion>()) }
    LaunchedEffect(camera) {
        snapshotFlow { OpenMaps(latest, camera.viewport) }.collect { open = it.after(open) }
    }
    return open
}

/**
 * Decides which maps are open (SDD §12.6). To open one, MapLibre loads the whole style again, so they are opened
 * before they are needed, and closed only when another one opens.
 */
internal data class OpenMaps(
    private val regions: List<OfflineRegion>,
    private val viewport: MapViewport,
) {
    private val ready = regions.filter { it.filePath != null }

    /** The screen and what it will show after a gesture. */
    private val soon = viewport.box(viewport.radiusM)

    /** The most detailed maps go last, because they cover the others. */
    fun after(open: List<OfflineRegion>): List<OfflineRegion> {
        val still = open.mapNotNull { known -> ready.find { it.id == known.id } }
        if (still.size == open.size && MapSourceKind.entries.all { isEnough(still, it) }) return still
        val near = viewport.box(NEAR_SCREENS * viewport.radiusM)
        return MapSourceKind.entries
            .flatMap { kind ->
                ready
                    .filter { it.look.kind == kind && it.bounds.touches(near) }
                    .sortedBy { it.bounds.box.distanceTo(viewport.center) }
                    .take(MAX_OPEN)
            }.sortedWith(compareBy({ it.maxZoom }, { it.id.value }))
    }

    private fun isEnough(
        open: List<OfflineRegion>,
        kind: MapSourceKind,
    ): Boolean {
        val seen = ready.filter { it.look.kind == kind && it.bounds.touches(soon) }
        return open.containsAll(seen) || seen.count { it in open } == MAX_OPEN
    }

    private companion object {
        /** Of each kind. Only from so far that no detail can be seen are there more on the screen. */
        const val MAX_OPEN = 8

        /** When one opens, those that are a bit farther open too. */
        const val NEAR_SCREENS = 2
    }
}

/** In degrees, which are enough to compare. */
private data class Box(
    val latitude: Double,
    val longitude: Double,
    val halfHeight: Double,
    val halfWidth: Double,
)

private fun MapViewport.box(radiusM: Double): Box {
    val degrees = radiusM / METERS_PER_DEGREE
    val shrink = cos(Math.toRadians(center.latitude)).coerceAtLeast(MIN_SHRINK)
    return Box(center.latitude, center.longitude, degrees, (degrees / shrink).coerceAtMost(HALF_TURN))
}

private val BoundingBox.box: Box
    get() {
        val width = if (crossesAntimeridian) east - west + 2 * HALF_TURN else east - west
        val south = southWest.latitude
        val north = northEast.latitude
        return Box((south + north) / 2, west + width / 2, (north - south) / 2, width / 2)
    }

private fun BoundingBox.touches(other: Box): Boolean {
    val mine = box
    return abs(mine.latitude - other.latitude) <= mine.halfHeight + other.halfHeight &&
        turnBetween(mine.longitude, other.longitude) <= mine.halfWidth + other.halfWidth
}

private fun Box.distanceTo(place: LatLonE7): Double =
    abs(latitude - place.latitude) + turnBetween(longitude, place.longitude)

/** The short way around the globe. */
private fun turnBetween(
    one: Double,
    other: Double,
): Double = abs((one - other).mod(2 * HALF_TURN)).let { minOf(it, 2 * HALF_TURN - it) }

private const val METERS_PER_DEGREE = 111_320.0
private const val HALF_TURN = 180.0
private const val MIN_SHRINK = 0.01
