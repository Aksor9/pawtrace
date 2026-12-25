package org.pawtrace.feature.map.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.PlaceIcons
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.fileName
import org.pawtrace.core.designsystem.phone.rememberFileChooser
import org.pawtrace.core.designsystem.phone.rememberFilePicker
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.UserMarker
import org.pawtrace.feature.map.R
import org.pawtrace.core.designsystem.R as DesignR

/** The zones for the alerts and the markers of the user. */
@Composable
fun PlacesRoute(
    links: PlacesLinks,
    modifier: Modifier = Modifier,
    viewModel: PlacesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nameless = stringResource(R.string.zone_nameless)
    val pickFile = rememberFilePicker { viewModel.onFilePicked(it, nameless) }
    val chooseFile = rememberFileChooser(GEOJSON, viewModel::onFileChosen)
    val title = stringResource(R.string.places_title)
    val saveFile = { chooseFile(fileName(title, viewModel.now, EXTENSION)) }
    PlacesScreen(state, links, pickFile, saveFile, modifier)
}

@Composable
internal fun PlacesScreen(
    state: PlacesUiState,
    links: PlacesLinks,
    onPickFile: () -> Unit,
    onSaveFile: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.places_title), onBack = links.onBack)
    if (state.zones == null) {
        SkeletonList()
    } else {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.Medium),
            Arrangement.spacedBy(Spacing.Medium),
        ) {
            Zones(state.zones, state, links, onPickFile)
            Markers(state.markers, links)
            if (state.zones.isNotEmpty() || state.markers.isNotEmpty()) Export(state.export, onSaveFile)
        }
    }
}

@Composable
private fun Zones(
    zones: List<Geofence>,
    state: PlacesUiState,
    links: PlacesLinks,
    onPickFile: () -> Unit,
) = Section(R.string.places_zones, R.string.places_zones_text) {
    zones.forEach { zone ->
        PlaceItem(zone.name, sizeText(zone.shape, state.units), painterResource(DesignR.drawable.ic_zone)) {
            links.onOpenZone(zone.id)
        }
    }
    Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        when (val import = state.import) {
            is ZoneImport.Done -> {
                Text(pluralStringResource(R.plurals.places_imported, import.count, import.count))
            }

            is ZoneImport.Failed -> {
                Problem(import.error) { onPickFile() }
            }

            is ZoneImport.None, is ZoneImport.Running -> {}
        }
        ActionButtonLarge(
            stringResource(R.string.places_new_zone),
            { links.onOpenZone(null) },
            Modifier.fillMaxWidth(),
            icon = painterResource(DesignR.drawable.ic_add),
        )
        OutlinedButton(
            onPickFile,
            Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical),
            enabled = state.import != ZoneImport.Running,
        ) {
            Icon(
                painterResource(DesignR.drawable.ic_file_import),
                contentDescription = null,
                Modifier.padding(end = Spacing.Small),
            )
            Text(stringResource(R.string.places_import))
        }
    }
}

@Composable
private fun Markers(
    markers: List<UserMarker>,
    links: PlacesLinks,
) = Section(R.string.places_markers, R.string.places_markers_text) {
    markers.forEach { marker ->
        val icon = PlaceIcons.of(marker.iconKey)
        val label = stringResource(icon.label)
        PlaceItem(marker.name, label.takeIf { it != marker.name }, PlaceIcons.painter(marker.iconKey)) {
            links.onOpenMarker(marker.id)
        }
    }
    ActionButtonLarge(
        stringResource(R.string.places_new_marker),
        { links.onOpenMarker(null) },
        Modifier.fillMaxWidth().padding(horizontal = Spacing.Medium),
        icon = painterResource(DesignR.drawable.ic_add),
    )
}

@Composable
private fun Export(
    export: PlacesExport,
    onSaveFile: () -> Unit,
) = Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    Text(stringResource(R.string.places_export_text))
    when (export) {
        is PlacesExport.None, is PlacesExport.Running -> {}

        is PlacesExport.Saved -> {
            Text(stringResource(R.string.places_exported))
        }

        is PlacesExport.Failed -> {
            Problem(export.error) { onSaveFile() }
        }
    }
    SecondaryActionLarge(
        stringResource(R.string.places_export),
        onSaveFile,
        Modifier.fillMaxWidth(),
        enabled = export != PlacesExport.Running,
    )
}

@Composable
private fun Section(
    title: Int,
    text: Int,
    content: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    SectionTitle(title)
    Text(stringResource(text), Modifier.padding(horizontal = Spacing.Medium))
    content()
}

@Composable
private fun PlaceItem(
    name: String,
    details: String?,
    icon: Painter,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    leadingContent = { Icon(icon, contentDescription = null) },
    supportingContent = details?.let { { Text(it) } },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(name) }

@Composable
internal fun sizeText(
    shape: Geofence.Shape,
    units: Units,
): String =
    when (shape) {
        is Geofence.Shape.Circle -> {
            stringResource(R.string.zone_circle_size, distanceText(shape.radiusM, units))
        }

        is Geofence.Shape.Polygon -> {
            pluralStringResource(R.plurals.zone_corners, shape.outer.size, shape.outer.size)
        }
    }

private const val GEOJSON = "application/geo+json"
private const val EXTENSION = "geojson"
