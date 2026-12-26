package org.pawtrace.feature.map.measure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.compassText
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.MapAttribution
import org.pawtrace.core.mapui.OfflineMap
import org.pawtrace.core.mapui.ScaleBar
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.rememberMapCameraState
import org.pawtrace.core.mapui.camera.rememberOpenMaps
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.feature.map.R
import org.pawtrace.feature.map.places.Around
import org.pawtrace.feature.map.places.GoTo
import org.pawtrace.feature.map.places.Middle
import org.pawtrace.feature.map.places.Placement
import org.pawtrace.feature.map.places.rememberPlacement
import org.pawtrace.feature.map.places.showStart
import org.pawtrace.feature.map.places.toMapContent

@Composable
fun MeasureRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = MeasureRoute(onBack, rememberMapCameraState(), modifier)

@Composable
internal fun MeasureRoute(
    onBack: () -> Unit,
    camera: MapCameraState,
    modifier: Modifier = Modifier,
    viewModel: MeasureViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MeasureScreen(state, camera, rememberPlacement(), viewModel::measureFrom, onBack, modifier)
}

@Composable
internal fun MeasureScreen(
    state: MeasureUiState,
    camera: MapCameraState,
    placement: Placement,
    onMeasureFrom: (LatLonE7) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.measure_title), onBack = onBack)
    val around = state.around
    if (around == null) {
        SkeletonList()
    } else {
        BoxWithConstraints(Modifier.weight(1f)) {
            val panelHeight = maxHeight * MAX_PANEL_FRACTION
            Column {
                MeasureMap(state, around, camera, placement, Modifier.weight(1f))
                Column(
                    Modifier.heightIn(max = panelHeight).verticalScroll(rememberScrollState()).padding(Spacing.Medium),
                    Arrangement.spacedBy(Spacing.Small),
                ) {
                    Result(state.from, camera.viewport.center, around.units)
                    GoTo(around) {
                        placement.isMoved = true
                        camera.centerOn(it)
                    }
                }
            }
        }
        ActionButtonLarge(
            stringResource(R.string.measure_from_here),
            { onMeasureFrom(camera.viewport.center) },
            Modifier.fillMaxWidth().padding(Spacing.Medium),
        )
    }
}

@Composable
private fun Result(
    from: LatLonE7?,
    to: LatLonE7,
    units: Units,
) {
    if (from == null) {
        Text(stringResource(R.string.measure_first))
        return
    }
    val distance = distanceText(Geodesy.distanceM(from, to), units)
    val bearing = Geodesy.initialBearingDeg(from, to)?.let { compassText(it) }
    Text(listOfNotNull(distance, bearing).joinToString(" · "), style = MaterialTheme.typography.headlineMedium)
    Text(stringResource(R.string.measure_line))
}

@Composable
private fun MeasureMap(
    state: MeasureUiState,
    around: Around,
    camera: MapCameraState,
    placement: Placement,
    modifier: Modifier = Modifier,
) = Box(modifier.fillMaxWidth().clipToBounds()) {
    LaunchedEffect(state.start.isNotEmpty()) {
        if (!placement.isStarted && !placement.isMoved && state.start.isNotEmpty()) {
            placement.isStarted = true
            camera.showStart(state.start, radiusM = null)
        }
    }
    val maps = rememberOpenMaps(camera, around.maps)
    OfflineMap(
        camera,
        stringResource(R.string.measure_map_description),
        Modifier.fillMaxSize(),
        around.toMapContent(corners = state.from?.let { listOf(it, camera.viewport.center) }.orEmpty()),
        maps,
        onGesture = { placement.isMoved = true },
    )
    Middle(radiusDp = null)
    Column(Modifier.align(Alignment.BottomStart).padding(Spacing.Small)) {
        ScaleBar(camera.viewport.metersPerDp, around.units)
        MapAttribution(maps)
    }
}

private const val MAX_PANEL_FRACTION = 0.5f
