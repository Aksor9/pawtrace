package org.pawtrace.feature.map

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.map.MapLayer

/** What the user wants on the map (RF-MAP-08). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LayersSheet(
    layers: Set<MapLayer>,
    onEvent: (MapUiEvent) -> Unit,
    links: MapLinks,
    onClose: () -> Unit,
) = ModalBottomSheet(onClose) {
    val leave = { open: () -> Unit ->
        onClose()
        open()
    }
    LayersMenu(layers, onEvent, { leave(links.onOpenPlaces) }, { leave(links.onMeasure) })
}

@Composable
internal fun LayersMenu(
    layers: Set<MapLayer>,
    onEvent: (MapUiEvent) -> Unit,
    onOpenPlaces: () -> Unit,
    onMeasure: () -> Unit,
) = Column(Modifier.verticalScroll(rememberScrollState())) {
    SectionTitle(R.string.layers_title)
    MapLayer.entries.forEach { layer ->
        SwitchRow(stringResource(layer.title), layer in layers, layer.help?.let { stringResource(it) }) {
            onEvent(MapUiEvent.LayerToggled(layer, it))
        }
    }
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        LinkButton(R.string.layers_places, onOpenPlaces)
        LinkButton(R.string.measure_title, onMeasure)
    }
}

@Composable
private fun LinkButton(
    @StringRes text: Int,
    onClick: () -> Unit,
) = OutlinedButton(onClick, Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical)) { Text(stringResource(text)) }

@get:StringRes
private val MapLayer.title: Int
    get() =
        when (this) {
            MapLayer.BASE -> R.string.layer_base
            MapLayer.RELIEF -> R.string.layer_relief
            MapLayer.TRACKS -> R.string.layer_tracks
            MapLayer.ZONES -> R.string.layer_zones
            MapLayer.MARKERS -> R.string.layer_markers
            MapLayer.NODES -> R.string.layer_nodes
        }

/** Only where the name does not say it all. */
@get:StringRes
private val MapLayer.help: Int?
    get() =
        when (this) {
            MapLayer.BASE -> R.string.layer_base_help
            MapLayer.TRACKS -> R.string.layer_tracks_help
            MapLayer.ZONES -> R.string.layer_zones_help
            MapLayer.NODES -> R.string.layer_nodes_help
            else -> null
        }
