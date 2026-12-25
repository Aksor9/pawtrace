package org.pawtrace.core.mapui.content

import android.animation.ValueAnimator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.pawtrace.core.designsystem.component.PlaceIcons
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.mapui.marker.MapImage
import org.pawtrace.core.mapui.marker.MarkerPainter
import org.pawtrace.core.mapui.marker.MarkerStyle
import org.pawtrace.core.mapui.marker.forMap
import org.pawtrace.core.mapui.style.ErrorCircle
import org.pawtrace.core.mapui.style.GeoJson
import org.pawtrace.core.mapui.style.MapLayers
import org.pawtrace.core.mapui.style.MapSources
import org.pawtrace.core.mapui.style.PlacesGeoJson
import org.pawtrace.core.mapui.style.write

/** Keeps the sources of the [style] as the [content] says. */
@Composable
internal fun ContentEffects(
    style: Style,
    content: MapContent,
) {
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary
    val latest by rememberUpdatedState(content.inThemeColors())
    val painter = rememberMarkerPainter(content)
    val images = remember(style, painter) { MapImages(style, density) }
    LaunchedEffect(style, images) {
        images.add(MapImage.Fixed, painter)
        var shown: MapContent? = null
        snapshotFlow { latest }.conflate().collect { next ->
            // A marker without its picture would not be seen, so pictures go first.
            images.add(next.images(), painter)
            style.show(next.changesSince(shown, accent))
            shown = next
        }
    }
    PulsingRings(style, isActive = content.subjects.any { it.freshness == Freshness.LOST })
}

private fun MapContent.images(): List<MapImage> =
    subjects.map(MapImage::of) + places.map { MapImage.OfPlace(it.iconKey) } + names().map(MapImage::OfName)

private fun MapContent.names(): List<String> =
    subjects.map { it.name } + zones.map { it.name } + places.map { it.name } + nodes.map { it.name } +
        tracks.mapNotNull { it.name }

/** At night the colours of the animals give way to red. */
@Composable
private fun MapContent.inThemeColors() =
    copy(
        subjects = subjects.map { it.copy(color = PawTraceTheme.subjectColor(it.color)) },
        tracks = tracks.map { it.copy(color = PawTraceTheme.subjectColor(it.color)) },
        cursor = cursor?.run { copy(color = PawTraceTheme.subjectColor(color)) },
        dots = dots.map { it.copy(color = PawTraceTheme.subjectColor(it.color)) },
    )

@Composable
private fun rememberMarkerPainter(content: MapContent): MarkerPainter {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = markerStyle()
    val icons =
        content.subjects
            .map { it.iconKey }
            .distinct()
            .associateWith { SubjectIcons.painter(it) }
    val known = icons.mapNotNull { (key, painter) -> painter?.let { key to it } }.toMap()
    val places = PlaceIcons.all.associate { it.key to PlaceIcons.painter(it.key) }
    return remember(density, measurer, style, known, places) {
        MarkerPainter(density, measurer, style, known, places)
    }
}

@Composable
internal fun markerStyle(): MarkerStyle {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    return MarkerStyle(
        halo = colors.surface,
        ink = colors.onSurface,
        accent = colors.primary,
        inks = PawTraceTheme.subjectInks,
        status = PawTraceTheme.status,
        initial = type.titleMedium,
        name = type.labelLarge,
    )
}

/** Only what is different, because MapLibre computes a source again whenever it is written. */
private suspend fun MapContent.changesSince(
    shown: MapContent?,
    accent: Color,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): Map<String, String> =
    withContext(dispatcher) {
        buildMap {
            if (subjects != shown?.subjects) {
                val (selected, others) = subjects.partition { it.isSelected }
                put(MapSources.SUBJECTS, GeoJson.subjects(others))
                put(MapSources.SELECTED, GeoJson.subjects(selected))
            }
            if (tracks != shown?.tracks) put(MapSources.TRACKS, GeoJson.tracks(tracks))
            if (cursor != shown?.cursor) put(MapSources.CURSOR, GeoJson.cursor(cursor))
            if (dots != shown?.dots) put(MapSources.DOTS, GeoJson.dots(dots))
            if (zones != shown?.zones || corners != shown.corners) {
                put(MapSources.ZONES, PlacesGeoJson.zones(zones, corners))
            }
            if (places != shown?.places) put(MapSources.PLACES, PlacesGeoJson.places(places))
            if (nodes != shown?.nodes) put(MapSources.NODES, PlacesGeoJson.nodes(nodes))
            if (user != shown?.user) put(MapSources.USER, GeoJson.user(user))
            val circles = errorCircles(accent)
            if (circles != shown?.errorCircles(accent)) put(MapSources.UNCERTAINTY, GeoJson.uncertainty(circles))
        }
    }

private fun MapContent.errorCircles(accent: Color): List<ErrorCircle> =
    subjects.mapNotNull { marker -> marker.uncertaintyM?.let { ErrorCircle(marker.position, it, marker.color) } } +
        listOfNotNull(user?.run { accuracyM?.let { ErrorCircle(position, it, accent) } })

private fun Style.show(sources: Map<String, String>) = sources.forEach { (source, data) -> write(source, data) }

/** The pictures that a style already has. */
private class MapImages(
    private val style: Style,
    private val density: Density,
) {
    private val added = mutableSetOf<String>()

    fun add(
        images: List<MapImage>,
        painter: MarkerPainter,
    ) = images.forEach { image ->
        if (style.isFullyLoaded && added.add(image.id)) {
            style.addImage(image.id, painter.paint(image).forMap(density))
        }
    }
}

/** Calls the attention to what is lost. It stops when nobody looks, and it is still for who wants no animations. */
@Composable
private fun PulsingRings(
    style: Style,
    isActive: Boolean,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(style, isActive, lifecycle) {
        if (!isActive || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var step = 0
            while (this.isActive && style.isFullyLoaded) {
                val progress = step.toFloat() / PULSE_STEPS
                MapLayers.Rings.forEach { id ->
                    style.getLayerAs<CircleLayer>(id)?.setProperties(
                        PropertyFactory.circleRadius(RING_START_DP + RING_GROWTH_DP * progress),
                        PropertyFactory.circleStrokeOpacity(1 - progress),
                    )
                }
                step = (step + 1) % (PULSE_STEPS + 1)
                delay(PULSE_STEP_MS)
            }
        }
    }
}

private const val RING_START_DP = 20f
private const val RING_GROWTH_DP = 24f

/** Ten images per second are enough, and they use less battery than sixty. */
private const val PULSE_STEP_MS = 100L
private const val PULSE_STEPS = 14
