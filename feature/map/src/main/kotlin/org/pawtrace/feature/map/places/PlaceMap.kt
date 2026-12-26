package org.pawtrace.feature.map.places

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.place.ZoneDraft
import org.pawtrace.core.domain.place.ZoneKind
import org.pawtrace.core.geo.boundsAround
import org.pawtrace.core.mapui.MapAttribution
import org.pawtrace.core.mapui.OfflineMap
import org.pawtrace.core.mapui.ScaleBar
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.rememberOpenMaps
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.MapTap
import org.pawtrace.core.mapui.content.PlaceMarker
import org.pawtrace.core.mapui.content.UserMarker
import org.pawtrace.core.mapui.content.ZoneArea
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.feature.map.R

/** The map of an editor. What the user places is in its middle. */
@Composable
internal fun PlaceMap(
    form: EditPlaceUiState.Form,
    camera: MapCameraState,
    placement: Placement,
    onEvent: (EditPlaceUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) = Box(modifier.fillMaxWidth().clipToBounds()) {
    val zone = form.draft as? ZoneDraft
    val radiusM = zone?.takeIf { it.kind == ZoneKind.CIRCLE && it.problem == null }?.radiusM?.toDouble()
    val corners = zone?.takeIf { it.kind == ZoneKind.POLYGON }?.corners
    LaunchedEffect(form.start.isNotEmpty()) {
        // Once, and never when the user is already looking at some other place.
        if (!placement.isStarted && !placement.isMoved && form.start.isNotEmpty()) {
            placement.isStarted = true
            camera.showStart(form.start, radiusM)
        }
    }
    val maps = rememberOpenMaps(camera, form.around.maps)
    OfflineMap(
        camera,
        stringResource(R.string.place_map_description),
        Modifier.fillMaxSize(),
        form.around.toMapContent(form.polygon?.let { ZoneArea(form.draft.name, it) }, corners.orEmpty()),
        maps,
        onTap = { if (corners != null && it is MapTap.OnGround) onEvent(EditPlaceUiEvent.CornerAdded(it.position)) },
        onGesture = { placement.isMoved = true },
    )
    Middle(radiusM?.let { it / camera.viewport.metersPerDp })
    Column(Modifier.align(Alignment.BottomStart).padding(Spacing.Small)) {
        ScaleBar(camera.viewport.metersPerDp, form.around.units)
        MapAttribution(maps)
    }
}

internal fun MapCameraState.showStart(
    places: List<LatLonE7>,
    radiusM: Double?,
) {
    val only = places.singleOrNull()
    when {
        only == null -> fit(places)
        radiusM == null -> centerOn(only)
        else -> show(boundsAround(only, radiusM))
    }
}

/** @param drawn what the user is drawing now. */
internal fun Around.toMapContent(
    drawn: ZoneArea? = null,
    corners: List<LatLonE7> = emptyList(),
) = MapContent(
    user = user?.let { UserMarker(it) },
    zones = zones.map { ZoneArea(it.name, it.shape) } + listOfNotNull(drawn),
    places = markers.map { PlaceMarker(it.name, it.iconKey, it.position) },
    corners = corners,
)

/** A cross in the middle, with the circle around it if there is one. The map moves under it. */
@Composable
internal fun Middle(radiusDp: Double?) {
    val halo = MaterialTheme.colorScheme.surface
    val line = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        if (radiusDp != null) {
            val radius = radiusDp.toFloat().dp.toPx()
            drawCircle(line.copy(alpha = AREA_ALPHA), radius)
            drawCircle(halo, radius, style = Stroke(HALO.toPx()))
            drawCircle(line, radius, style = Stroke(LINE.toPx()))
        }
        cross(halo, HALO.toPx())
        cross(line, LINE.toPx())
    }
}

/** Open in the centre, to see what is there. */
private fun DrawScope.cross(
    color: Color,
    width: Float,
) {
    val inner = CROSS_GAP.toPx()
    val outer = CROSS_ARM.toPx()
    listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f)).forEach {
        drawLine(color, center + it * inner, center + it * outer, width)
    }
}

private const val AREA_ALPHA = 0.12f
private val HALO = 5.dp
private val LINE = 2.5.dp
private val CROSS_GAP = 5.dp
private val CROSS_ARM = 20.dp
