package org.pawtrace.core.mapui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asImageBitmap
import org.maplibre.android.maps.MapLibreMap

/** Gives the pictures that others ask the [camera] for. */
@Composable
internal fun PictureEffect(
    map: MapLibreMap,
    camera: MapCameraState,
) = LaunchedEffect(map, camera) {
    for (picture in camera.pictures) map.snapshot { picture.complete(it.asImageBitmap()) }
}
