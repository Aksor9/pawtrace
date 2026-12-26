package org.pawtrace.core.mapui

import android.content.Context
import android.view.View
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.pawtrace.core.mapui.camera.CameraEffects
import org.pawtrace.core.mapui.camera.GestureEffect
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.PictureEffect
import org.pawtrace.core.mapui.content.ContentEffects
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.MapTap
import org.pawtrace.core.mapui.content.TapEffect
import org.pawtrace.core.mapui.grid.UtmGrid
import org.pawtrace.core.mapui.marker.rememberPlacePictures
import org.pawtrace.core.mapui.style.GeoJson
import org.pawtrace.core.mapui.style.MapSources
import org.pawtrace.core.mapui.style.Reading
import org.pawtrace.core.mapui.style.StyleComposer
import org.pawtrace.core.mapui.style.write
import org.pawtrace.core.model.OfflineRegion

/**
 * The map (ADR-002). It never uses the network: where there is no offline map, it shows a grid of kilometres
 * (RF-MAP-12).
 *
 * @param description what a screen reader says. The map can not be read otherwise, so whatever is
 *   on it must be in a list too.
 * @param maps what to draw under the [content], from [rememberOpenMaps]. The screen has to show their
 *   [MapAttribution].
 * @param contentPadding space that other things cover: the centre of the map is that of the rest.
 * @param canTurn or the north is always up.
 * @param onGesture the user moves the map with the fingers.
 */
@Composable
fun OfflineMap(
    camera: MapCameraState,
    description: String,
    modifier: Modifier = Modifier,
    content: MapContent = MapContent(),
    maps: List<OfflineRegion> = emptyList(),
    contentPadding: PaddingValues = PaddingValues(),
    canTurn: Boolean = true,
    onTap: (MapTap) -> Unit = {},
    onGesture: () -> Unit = {},
) {
    val colors = MapColors.current
    val described = modifier.clearAndSetSemantics { contentDescription = description }
    if (LocalInspectionMode.current) {
        Box(described.fillMaxSize().background(colors.background))
        return
    }
    val mapView = rememberMapView(colors.background)
    AndroidView({ mapView }, described)
    val map by produceState<MapLibreMap?>(null, mapView) { mapView.getMapAsync { value = it } }
    var isLoaded by remember(mapView) { mutableStateOf(false) }
    // Android measures with it how long the app takes to start (RNF-PERF-01).
    ReportDrawnWhen { isLoaded }
    map?.let {
        CameraEffects(it, mapView, camera, contentPadding)
        GestureEffect(it, onGesture)
        LaunchedEffect(it, canTurn) { it.uiSettings.isRotateGesturesEnabled = canTurn }
        FrameRateEffect(it)
        val style = loadedStyle(it, colors, maps)
        if (style != null) {
            LaunchedEffect(style) { isLoaded = true }
            GridEffect(style, camera)
            ContentEffects(style, content)
            TapEffect(it, style, onTap)
            PictureEffect(it, camera)
        }
    }
}

@Composable
private fun rememberMapView(background: Color): MapView {
    val context = LocalContext.current
    val mapView = remember { createMapView(context, background) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(mapView, lifecycle) {
        val callbacks = MapLifecycle(MapViewCallbacks(mapView))
        // It receives at once all the events that bring it to the current state.
        lifecycle.addObserver(callbacks)
        context.applicationContext.registerComponentCallbacks(callbacks)
        onDispose {
            context.applicationContext.unregisterComponentCallbacks(callbacks)
            lifecycle.removeObserver(callbacks)
            callbacks.release()
        }
    }
    return mapView
}

private fun createMapView(
    context: Context,
    background: Color,
): MapView {
    LocalOnly.install(context)
    val options =
        MapLibreMapOptions
            .createFromAttributes(context)
            .foregroundLoadColor(background.toArgb())
            // The app has its own, which follow its theme and its language.
            .compassEnabled(false)
            .logoEnabled(false)
            .attributionEnabled(false)
            .tiltGesturesEnabled(false)
            .maxZoomPreference(StyleComposer.MAX_ZOOM.toDouble())
    return MapView(context, options).apply {
        onCreate(null)
        // The description of the composable says more than those of the views inside.
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
}

private class MapViewCallbacks(
    private val view: MapView,
) : MapLifecycleCallbacks {
    override fun onStart() = view.onStart()

    override fun onResume() = view.onResume()

    override fun onPause() = view.onPause()

    override fun onStop() = view.onStop()

    override fun onDestroy() = view.onDestroy()

    override fun onLowMemory() = view.onLowMemory()
}

/** The style once it is ready to receive data, or `null` while it loads. */
@Composable
private fun loadedStyle(
    map: MapLibreMap,
    colors: MapColors,
    maps: List<OfflineRegion>,
): Style? {
    val density = LocalDensity.current
    val reading = Reading(LocalLocale.current.language, density.fontScale)
    val pictures = rememberPlacePictures(colors.map)
    var style by remember(map) { mutableStateOf<Style?>(null) }
    val json by produceState<String?>(null, colors, reading, maps) {
        value = withContext(Dispatchers.Default) { StyleComposer.compose(colors, maps, reading) }
    }
    LaunchedEffect(map, json, pictures) {
        val builder = Style.Builder().fromJson(json ?: return@LaunchedEffect)
        pictures.forEach { (id, picture) -> builder.withImage(id, picture) }
        style = null
        map.setStyle(builder) { style = it }
    }
    return style
}

@Composable
private fun GridEffect(
    style: Style,
    camera: MapCameraState,
) {
    LaunchedEffect(style, camera) {
        var grid: UtmGrid? = null
        snapshotFlow { camera.viewport }.collect { viewport ->
            if (grid?.covers(viewport) != true) {
                grid = UtmGrid.around(viewport)
                style.write(MapSources.GRID, GeoJson.grid(grid?.lines().orEmpty()))
            }
        }
    }
}
