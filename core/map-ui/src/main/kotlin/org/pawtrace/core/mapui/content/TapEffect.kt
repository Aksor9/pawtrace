package org.pawtrace.core.mapui.content

import android.graphics.PointF
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.mapui.style.MapLayers
import org.pawtrace.core.mapui.style.MapSources
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import kotlin.math.hypot

/** Says what the user touches. A finger is thicker than a marker, so the nearest one wins. */
@Composable
internal fun TapEffect(
    map: MapLibreMap,
    style: Style,
    onTap: (MapTap) -> Unit,
) {
    val current by rememberUpdatedState(onTap)
    val reach = with(LocalDensity.current) { TouchTarget.Minimum.toPx() / 2 }
    DisposableEffect(map, style) {
        val listener =
            MapLibreMap.OnMapClickListener { place ->
                val touched = map.whatIsAt(map.projection.toScreenLocation(place), reach, style)
                current(touched ?: MapTap.OnGround(place.position()))
                true
            }
        map.addOnMapClickListener(listener)
        onDispose { map.removeOnMapClickListener(listener) }
    }
}

private fun MapLibreMap.whatIsAt(
    point: PointF,
    reach: Float,
    style: Style,
): MapTap? {
    val area = RectF(point.x - reach, point.y - reach, point.x + reach, point.y + reach)
    val nearest =
        queryRenderedFeatures(area, MapLayers.GROUPS, *MapLayers.Markers.toTypedArray()).minByOrNull { feature ->
            projection.toScreenLocation(feature.latLng()).let { hypot(it.x - point.x, it.y - point.y) }
        }
    return when {
        nearest == null || !style.isFullyLoaded -> null
        nearest.hasProperty(GROUP_COUNT) -> MapTap.OnGroup(style.membersOf(nearest))
        else -> MapTap.OnSubject(nearest.subjectId())
    }
}

private fun Style.membersOf(group: Feature): List<SubjectId> =
    getSourceAs<GeoJsonSource>(MapSources.SUBJECTS)
        ?.getClusterLeaves(group, Long.MAX_VALUE, 0)
        ?.features()
        .orEmpty()
        .map { it.subjectId() }

/** The world repeats itself to the sides, and there the longitude goes on. */
private fun LatLng.position() = with(wrap()) { LatLonE7.ofDegrees(latitude, longitude) }

private fun Feature.latLng(): LatLng = with(geometry() as Point) { LatLng(latitude(), longitude()) }

private fun Feature.subjectId() = SubjectId(getStringProperty("id"))

private const val GROUP_COUNT = "point_count"
