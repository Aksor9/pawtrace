package org.pawtrace.feature.offlinemaps.download

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.OneOf
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.component.WholeNumberSlider
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.format.sizeText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.geo.boundsAround
import org.pawtrace.core.geo.heightM
import org.pawtrace.core.geo.widthM
import org.pawtrace.core.mapui.MapAttribution
import org.pawtrace.core.mapui.OfflineMap
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.rememberOpenMaps
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.UserMarker
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.feature.offlinemaps.Progress
import org.pawtrace.feature.offlinemaps.R
import org.pawtrace.core.designsystem.R as DesignR

/** The first step of a download: where. */
@Composable
internal fun AreaScreen(
    state: DownloadMapUiState,
    camera: MapCameraState,
    picker: AreaPickerState,
    onEvent: (DownloadMapUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.download_area_title), onBack = onBack)
    val overview = state.overview
    if (overview is Overview.Offered) {
        OverviewOffer(overview.estimate, onEvent)
    } else if (state.maps != null) {
        AreaChoice(state, camera, picker, onEvent)
    }
}

@Composable
private fun ColumnScope.AreaChoice(
    state: DownloadMapUiState,
    camera: MapCameraState,
    picker: AreaPickerState,
    onEvent: (DownloadMapUiEvent) -> Unit,
) {
    val radiusM = (picker.radiusKm ?: state.defaultRadiusKm) * METERS_PER_KM
    var mapSize by remember { mutableStateOf(DpSize.Zero) }
    val area = picker.areaIn(camera.viewport, mapSize, radiusM)
    Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        state.error?.let { Warning(stringResource(it.message)) }
        (state.overview as? Overview.Downloading)?.let {
            Text(stringResource(R.string.download_world_coming))
            Progress(it.progress)
        }
        OneOf(AreaShape.entries, picker.shape, { stringResource(it.label) }, { picker.shape = it })
    }
    AreaMap(state, camera, picker, area, radiusM, { mapSize = it }, Modifier.weight(1f).padding(top = Spacing.Small))
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        Extent(state, camera, picker, area, radiusM)
        val name = stringResource(R.string.download_name_proposal, state.maps.orEmpty().size + 1)
        ActionButtonLarge(
            stringResource(R.string.download_area_choose),
            { area?.let { onEvent(DownloadMapUiEvent.AreaChosen(it, name)) } },
            Modifier.fillMaxWidth(),
            enabled = area != null,
        )
    }
}

@Composable
private fun AreaMap(
    state: DownloadMapUiState,
    camera: MapCameraState,
    picker: AreaPickerState,
    area: BoundingBox?,
    radiusM: Double,
    onSize: (DpSize) -> Unit,
    modifier: Modifier,
) = BoxWithConstraints(modifier.fillMaxWidth().clipToBounds()) {
    val size = DpSize(maxWidth, maxHeight)
    LaunchedEffect(size) { onSize(size) }
    var isPlaced by rememberSaveable { mutableStateOf(false) }
    val nearUser = state.nearUser
    LaunchedEffect(nearUser != null) {
        // Once, and never when the user is already looking at some other place.
        if (nearUser != null && !isPlaced) camera.show(nearUser)
        isPlaced = isPlaced || nearUser != null
    }
    val maps = rememberOpenMaps(camera, state.maps.orEmpty())
    OfflineMap(
        camera,
        stringResource(R.string.download_map_description),
        Modifier.fillMaxSize(),
        MapContent(user = state.user?.let { UserMarker(it) }),
        maps,
        canTurn = false,
        onGesture = { isPlaced = true },
    )
    val description = area?.let { stringResource(R.string.download_area_description, sidesText(it, state.units)) }
    AreaMark(picker, radiusM / camera.viewport.metersPerDp, description.orEmpty())
    MapAttribution(maps, Modifier.align(Alignment.BottomStart))
    AreaCorners(picker, size)
}

/** How big the area is. */
@Composable
private fun Extent(
    state: DownloadMapUiState,
    camera: MapCameraState,
    picker: AreaPickerState,
    area: BoundingBox?,
    radiusM: Double,
) {
    val isCircle = picker.shape == AreaShape.CIRCLE
    val radius = distanceText(radiusM, state.units)
    val sides = area?.let { sidesText(it, state.units) }.orEmpty()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (isCircle) stringResource(R.string.download_radius, radius) else sides, Modifier.weight(1f))
        state.nearUser?.let {
            // Not over the map, where it would cover a corner of the area.
            FilledTonalIconButton({ camera.show(it) }, Modifier.size(TouchTarget.Minimum)) {
                Icon(painterResource(DesignR.drawable.ic_locate), stringResource(R.string.download_center))
            }
        }
    }
    if (isCircle) {
        WholeNumberSlider(
            value = picker.radiusKm ?: state.defaultRadiusKm,
            range = Defaults.MAPS_DEFAULT_RADIUS_KM.range,
            name = stringResource(R.string.download_radius_name),
            text = radius,
            onChange = { picker.radiusKm = it },
            onFinish = { camera.show(boundsAround(camera.viewport.center, radiusM)) },
        )
    }
}

private val DownloadMapUiState.nearUser: BoundingBox?
    get() = user?.let { boundsAround(it, defaultRadiusKm * METERS_PER_KM) }

/** Without any map there is only a grid to look at, so the first thing is a map to find any place. */
@Composable
private fun OverviewOffer(
    estimate: Estimate,
    onEvent: (DownloadMapUiEvent) -> Unit,
) {
    val name = stringResource(R.string.download_world_name)
    val plan = (estimate as? Estimate.Ready)?.plan
    val bytes = plan?.bytes
    EmptyState(
        stringResource(R.string.download_world_title),
        stringResource(R.string.download_world_text),
        Modifier.verticalScroll(rememberScrollState()),
        icon = painterResource(DesignR.drawable.ic_map),
    ) {
        val problem = plan?.problem
        when {
            estimate is Estimate.Failed -> {
                Problem(estimate.error) { onEvent(DownloadMapUiEvent.RetryClicked) }
            }

            problem != null -> {
                Warning(stringResource(problem.message))
            }

            else -> {
                ActionButtonLarge(
                    text =
                        bytes?.let { stringResource(R.string.download_world, sizeText(it)) }
                            ?: stringResource(R.string.download_measuring),
                    onClick = { onEvent(DownloadMapUiEvent.OverviewClicked(name)) },
                    icon = painterResource(DesignR.drawable.ic_download),
                    enabled = bytes != null,
                )
            }
        }
        TextButton({ onEvent(DownloadMapUiEvent.OverviewDeclined) }, Modifier.heightIn(min = TouchTarget.Critical)) {
            Text(stringResource(R.string.download_world_decline))
        }
    }
}

@Composable
private fun sidesText(
    area: BoundingBox,
    units: Units,
): String = stringResource(R.string.download_sides, distanceText(area.widthM, units), distanceText(area.heightM, units))

@get:StringRes
private val AreaShape.label: Int
    get() =
        when (this) {
            AreaShape.RECTANGLE -> R.string.download_shape_rectangle
            AreaShape.SCREEN -> R.string.download_shape_screen
            AreaShape.CIRCLE -> R.string.download_shape_circle
        }

private const val METERS_PER_KM = 1000.0
