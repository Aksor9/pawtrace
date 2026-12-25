package org.pawtrace.feature.map

import androidx.compose.foundation.layout.size
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.R as DesignR

/** Controls of the map (RF-MAP-07, RF-MAP-08), of 56 dp to use them with gloves. The last ones are the most used. */
@Composable
internal fun MapButtons(
    mapBearingDeg: Double,
    onFaceNorth: () -> Unit,
    onLayers: () -> Unit,
    onEvent: (MapUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ColumnFromBottom(Spacing.Small, modifier) {
        if (mapBearingDeg != 0.0) {
            val arrow = Modifier.rotate(-mapBearingDeg.toFloat())
            MapButton(DesignR.drawable.ic_north, R.string.face_north, onFaceNorth, arrow)
        }
        MapButton(DesignR.drawable.ic_layers, R.string.layers_choose, onLayers)
        MapButton(DesignR.drawable.ic_fit, R.string.fit_all, { onEvent(MapUiEvent.FitAllClicked) })
        MapButton(DesignR.drawable.ic_locate, R.string.center_on_me, { onEvent(MapUiEvent.CenterOnMeClicked) })
    }
}

@Composable
private fun MapButton(
    icon: Int,
    description: Int,
    onClick: () -> Unit,
    iconModifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    FloatingActionButton(onClick, containerColor = colors.surfaceContainerHigh, contentColor = colors.onSurface) {
        Icon(painterResource(icon), stringResource(description), iconModifier.size(24.dp))
    }
}
