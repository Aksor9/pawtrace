package org.pawtrace.core.mapui.camera

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.pawtrace.core.model.LatLonE7

/** Joins the camera of MapLibre and that of the screen, in both directions. */
@Composable
internal fun CameraEffects(
    map: MapLibreMap,
    view: MapView,
    camera: MapCameraState,
    contentPadding: PaddingValues,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val padding =
        with(density) {
            doubleArrayOf(
                contentPadding.calculateStartPadding(direction).toPx().toDouble(),
                contentPadding.calculateTopPadding().toPx().toDouble(),
                contentPadding.calculateEndPadding(direction).toPx().toDouble(),
                contentPadding.calculateBottomPadding().toPx().toDouble(),
            )
        }
    DisposableEffect(map, camera, density) {
        map.cameraPosition = camera.viewport.toCameraPosition()

        fun update() {
            camera.viewport = map.viewport(view, density)
        }
        val onMove = MapLibreMap.OnCameraMoveListener { update() }
        val onIdle = MapLibreMap.OnCameraIdleListener { update() }
        map.addOnCameraMoveListener(onMove)
        map.addOnCameraIdleListener(onIdle)
        onDispose {
            map.removeOnCameraMoveListener(onMove)
            map.removeOnCameraIdleListener(onIdle)
        }
    }
    val mover = remember(map) { CameraMover(map) }
    LaunchedEffect(mover, camera, padding.toList()) {
        mover.setPadding(padding, margins = with(density) { FIT_MARGINS.map { it.roundToPx() } })
        camera.moves.collect(mover::go)
    }
}

/** Moves the camera, and does not lose a movement if what covers the map changes in the middle of it. */
private class CameraMover(
    private val map: MapLibreMap,
) {
    private var padding: DoubleArray? = null
    private var margins = emptyList<Int>()
    private var unfinished: CameraMove? = null

    fun setPadding(
        padding: DoubleArray,
        margins: List<Int>,
    ) {
        val isFirst = this.padding == null
        this.padding = padding
        this.margins = margins
        val pending = unfinished
        when {
            // The new movement carries the padding with it.
            pending != null -> go(pending)

            isFirst -> map.moveCamera(CameraUpdateFactory.paddingTo(padding))

            else -> move(CameraPosition.Builder(map.cameraPosition).padding(padding).build(), null)
        }
    }

    fun go(what: CameraMove) {
        val space = padding ?: return
        map.targetOf(what, space, margins)?.let { move(it, what) }
    }

    private fun move(
        target: CameraPosition,
        what: CameraMove?,
    ) {
        val update = CameraUpdateFactory.newCameraPosition(target)
        // Those who turned the animations off in the phone do not want them here either.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            map.moveCamera(update)
            return
        }
        // Starting a movement cancels the previous one, which then says so.
        map.cancelTransitions()
        unfinished = what
        map.animateCamera(
            update,
            MOVE_MS,
            object : MapLibreMap.CancelableCallback {
                override fun onCancel() = forget()

                override fun onFinish() = forget()
            },
        )
    }

    private fun forget() {
        unfinished = null
    }
}

@Composable
internal fun GestureEffect(
    map: MapLibreMap,
    onGesture: () -> Unit,
) {
    val latest by rememberUpdatedState(onGesture)
    DisposableEffect(map) {
        val listener =
            MapLibreMap.OnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) latest()
            }
        map.addOnCameraMoveStartedListener(listener)
        onDispose { map.removeOnCameraMoveStartedListener(listener) }
    }
}

private fun MapViewport.toCameraPosition() =
    CameraPosition
        .Builder()
        .target(center.toLatLng())
        .zoom(zoom)
        .bearing(bearingDeg)
        .build()

private fun MapLibreMap.viewport(
    view: MapView,
    density: Density,
): MapViewport {
    val position = cameraPosition
    val center = (position.target ?: LatLng(0.0, 0.0)).wrap()
    return with(density) {
        MapViewport(
            center = LatLonE7.ofDegrees(center.latitude, center.longitude),
            zoom = position.zoom,
            bearingDeg = position.bearing,
            widthDp = view.width.toDp().value,
            heightDp = view.height.toDp().value,
        )
    }
}

private fun MapLibreMap.targetOf(
    move: CameraMove,
    padding: DoubleArray,
    margins: List<Int>,
): CameraPosition? {
    val camera = CameraPosition.Builder(cameraPosition).padding(padding)
    return when (move) {
        is CameraMove.Center -> {
            camera.target(move.position.toLatLng()).zoom(maxOf(cameraPosition.zoom, move.minZoom)).build()
        }

        is CameraMove.Fit -> {
            val space = IntArray(padding.size) { padding[it].toInt() + margins[it] }
            val bounds = with(move.bounds) { LatLngBounds.from(north, east, south, west) }
            val fitted = getCameraForLatLngBounds(bounds, space, cameraPosition.bearing, 0.0)
            fitted?.let { camera.target(it.target).zoom(minOf(it.zoom, move.maxZoom)).build() }
        }

        CameraMove.FaceNorth -> {
            camera.bearing(0.0).build()
        }
    }
}

private fun LatLonE7.toLatLng() = LatLng(latitude, longitude)

/** Room for the markers, which are centred on their positions, and below them for their age and their name. */
private val FIT_MARGINS = listOf(48.dp, 48.dp, 48.dp, 72.dp)
private const val MOVE_MS = 500
