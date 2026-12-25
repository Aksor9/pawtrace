package org.pawtrace.core.mapui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import org.pawtrace.core.mapui.style.StyleComposer
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7

/** Where the map looks. The user moves it with the fingers, and the screen with the functions of this class. */
@Stable
class MapCameraState(
    initial: MapViewport = WORLD,
) {
    /** What is on the screen now. */
    var viewport: MapViewport by mutableStateOf(initial)
        internal set

    private val requests = Channel<CameraMove>(Channel.CONFLATED)

    /** Only the last one matters, and it waits until the map is ready. */
    internal val moves: Flow<CameraMove> = requests.receiveAsFlow()

    /** They wait too. */
    internal val pictures = Channel<CompletableDeferred<ImageBitmap>>(Channel.UNLIMITED)

    /** What the map shows now, without what the app puts over it. */
    suspend fun takePicture(): ImageBitmap = CompletableDeferred<ImageBitmap>().also { pictures.send(it) }.await()

    /** Goes to a position, close enough to see the paths around it. */
    fun centerOn(position: LatLonE7) {
        requests.trySend(CameraMove.Center(position, minZoom = CLOSE_ZOOM))
    }

    /** Goes to a position without changing the zoom, to follow something that moves. */
    fun keepOn(position: LatLonE7) {
        requests.trySend(CameraMove.Center(position, minZoom = 0.0))
    }

    /** Shows all the [positions] at once. Without any, the camera stays where it is. */
    fun fit(positions: Collection<LatLonE7>) = fit(positions, maxZoom = CLOSE_ZOOM)

    /** Goes as close as needed to tell apart the [positions] of a group. */
    fun expand(positions: Collection<LatLonE7>) = fit(positions, maxZoom = StyleComposer.MAX_ZOOM.toDouble())

    private fun fit(
        positions: Collection<LatLonE7>,
        maxZoom: Double,
    ) {
        GeoBounds.of(positions)?.let { requests.trySend(CameraMove.Fit(it, maxZoom, hasMarkers = true)) }
    }

    /** Shows a whole area, and not much more. Its centre is that of the map. */
    fun show(area: BoundingBox) {
        val east = if (area.crossesAntimeridian) area.east + GeoBounds.TURN else area.east
        val bounds = GeoBounds(area.southWest.latitude, area.west, area.northEast.latitude, east)
        requests.trySend(CameraMove.Fit(bounds, maxZoom = CLOSE_ZOOM, hasMarkers = false))
    }

    fun faceNorth() {
        requests.trySend(CameraMove.FaceNorth)
    }

    internal companion object {
        /** About 3 m per dp at middle latitudes: a valley fits in the screen. */
        const val CLOSE_ZOOM = 14.5

        private val WORLD = MapViewport(LatLonE7(0, 0), zoom = 1.0)

        val Saver: Saver<MapCameraState, Any> =
            listSaver(
                save = { with(it.viewport) { listOf(center.latE7, center.lonE7, zoom, bearingDeg) } },
                restore = { (latE7, lonE7, zoom, bearing) ->
                    val center = LatLonE7(latE7 as Int, lonE7 as Int)
                    MapCameraState(MapViewport(center, zoom as Double, bearing as Double))
                },
            )
    }
}

/** Camera of a screen, which survives a rotation of the phone and the death of the process. */
@Composable
fun rememberMapCameraState(): MapCameraState = rememberSaveable(saver = MapCameraState.Saver) { MapCameraState() }

internal sealed interface CameraMove {
    data class Center(
        val position: LatLonE7,
        val minZoom: Double,
    ) : CameraMove

    data class Fit(
        val bounds: GeoBounds,
        val maxZoom: Double,
        /** They need room for their texts. */
        val hasMarkers: Boolean,
    ) : CameraMove

    data object FaceNorth : CameraMove
}
