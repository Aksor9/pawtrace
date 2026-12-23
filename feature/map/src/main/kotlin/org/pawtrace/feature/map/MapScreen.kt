package org.pawtrace.feature.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.BottomSheetScaffoldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.settings.Hand
import org.pawtrace.core.mapui.OfflineMap
import org.pawtrace.core.mapui.ScaleBar
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.model.Heading

/** The map with everything on it (SDD §14.3). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapScreen(
    state: MapUiState,
    camera: MapCameraState,
    actions: MapActions,
    modifier: Modifier = Modifier,
    heading: () -> Heading? = { null },
    sheet: BottomSheetScaffoldState = rememberBottomSheetScaffoldState(),
) {
    val density = LocalDensity.current
    var handlePx by remember { mutableIntStateOf(0) }
    var peekPx by remember { mutableIntStateOf(0) }
    val peekHeight = with(density) { (handlePx + peekPx).toDp() }
    BoxWithConstraints(modifier) {
        val listHeight = maxHeight * MAX_LIST_FRACTION
        BottomSheetScaffold(
            sheetContent = {
                val isExpanded = sheet.bottomSheetState.targetValue == SheetValue.Expanded
                SubjectSheet(state, heading, isExpanded, listHeight, actions.onEvent) { peekPx = it }
            },
            scaffoldState = sheet,
            sheetPeekHeight = peekHeight,
            sheetDragHandle = {
                Box(
                    Modifier.onSizeChanged { handlePx = it.height },
                ) { BottomSheetDefaults.DragHandle() }
            },
        ) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            OfflineMap(
                camera = camera,
                description = stringResource(R.string.map_description),
                content = state.toMapContent(heading()),
                contentPadding = PaddingValues(top = statusBar + TOP_BAR_HEIGHT, bottom = peekHeight),
                onTap = { actions.onEvent(MapUiEvent.MapTapped(it)) },
                onGesture = { actions.onEvent(MapUiEvent.MapMoved) },
            )
            OverTheMap(state, camera, actions, heading, Modifier.padding(top = statusBar, bottom = peekHeight))
        }
    }
}

/** What this screen asks to others. */
internal class MapActions(
    val onEvent: (MapUiEvent) -> Unit,
    val onAllowLocation: () -> Unit = {},
    val onConnectionClick: () -> Unit = {},
)

@Composable
private fun OverTheMap(
    state: MapUiState,
    camera: MapCameraState,
    actions: MapActions,
    heading: () -> Heading?,
    modifier: Modifier,
) {
    Column(modifier.fillMaxSize().padding(Spacing.Small), Arrangement.spacedBy(Spacing.Small)) {
        StatusBar(state.connection, state.outingDuration, actions.onConnectionClick)
        Spacer(Modifier.weight(1f))
        // The buttons go on the side of the hand that holds the phone.
        val parts =
            listOf<@Composable () -> Unit>(
                { ScaleBar(camera.viewport.metersPerDp, state.units, Modifier.padding(Spacing.Small)) },
                { MapButtons(camera.viewport.bearingDeg, camera::faceNorth, actions.onEvent) },
            )
        val selected = state.selected
        val isQuestionBig = selected == null && state.explainsLocation && LocalDensity.current.fontScale >= BIG_FONT
        if (!isQuestionBig) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
                (if (state.hand == Hand.RIGHT) parts else parts.reversed()).forEach { it() }
            }
        }
        if (selected != null) {
            SubjectCard(selected, selected.id == state.choices.followed, state.units, heading, actions.onEvent)
        } else if (state.explainsLocation) {
            LocationCard(actions.onAllowLocation, { actions.onEvent(MapUiEvent.LocationDeclined) })
        }
    }
}

private const val MAX_LIST_FRACTION = 0.6f

/** From this size, the question about the location needs the place of the buttons. */
private const val BIG_FONT = 1.5f
private val TOP_BAR_HEIGHT = 56.dp
