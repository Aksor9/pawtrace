package org.pawtrace.feature.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.settings.Hand
import org.pawtrace.core.mapui.MapAttribution
import org.pawtrace.core.mapui.OfflineMap
import org.pawtrace.core.mapui.ScaleBar
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.rememberOpenMaps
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
    var statusBarPx by remember { mutableIntStateOf(0) }
    var cardPx by remember { mutableIntStateOf(0) }
    var thanksPx by remember { mutableIntStateOf(0) }
    BoxWithConstraints(modifier) {
        // With a large font on a small screen, a card needs the place of the animal in the worst state.
        val isPeekBig = peekPx > constraints.maxHeight * BIG_PEEK_FRACTION
        val shownPx = if (state.hasCard && isPeekBig) 0 else peekPx
        val peekHeight = with(density) { (handlePx + shownPx).toDp() }
        val listHeight = maxHeight * MAX_LIST_FRACTION
        BottomSheetScaffold(
            sheetContent = {
                val isExpanded = sheet.bottomSheetState.targetValue == SheetValue.Expanded
                // If collapsed and open were the same height, the scaffold would take the list for open.
                Column(Modifier.heightIn(min = with(density) { shownPx.toDp() } + 1.dp)) {
                    SubjectSheet(state, heading, isExpanded, listHeight, actions) { peekPx = it }
                }
            },
            scaffoldState = sheet,
            sheetPeekHeight = peekHeight,
            sheetDragHandle = {
                Box(
                    Modifier.onSizeChanged { handlePx = it.height },
                ) { BottomSheetDefaults.DragHandle() }
            },
        ) {
            // Empty if something above, such as the banner of the demo mode, already leaves that room.
            Box(Modifier.onSizeChanged { statusBarPx = it.height }.statusBarsPadding())
            val statusBar = with(density) { statusBarPx.toDp() }
            val top = statusBar + TOP_BAR_HEIGHT
            val card = with(density) { (if (state.hasCard) cardPx else 0).toDp() }
            val maps = rememberOpenMaps(camera, state.maps)
            // The thanks to the providers can take several lines, and would hide the age of an animal.
            val thanks = with(density) { (if (maps.isEmpty()) 0 else thanksPx).toDp() }
            // On a small screen some map is always left, or the camera would not know where to put the animal.
            val covered = peekHeight + card + thanks
            val bottom = covered.coerceAtMost(this@BoxWithConstraints.maxHeight - top - MIN_MAP_HEIGHT)
            OfflineMap(
                camera = camera,
                description = stringResource(R.string.map_description),
                content = state.toMapContent(heading()),
                maps = maps,
                contentPadding = PaddingValues(top = top, bottom = bottom.coerceAtLeast(0.dp)),
                onTap = { actions.onEvent(MapUiEvent.MapTapped(it)) },
                onGesture = { actions.onEvent(MapUiEvent.MapMoved) },
            )
            val overTheMap = Modifier.padding(top = statusBar, bottom = peekHeight)
            val attribution = @Composable { MapAttribution(maps, Modifier.onSizeChanged { thanksPx = it.height }) }
            OverTheMap(state, camera, actions, heading, overTheMap, attribution) { cardPx = it }
        }
    }
}

/** What this screen asks to others. */
internal class MapActions(
    val onEvent: (MapUiEvent) -> Unit,
    val onAllowLocation: () -> Unit = {},
    val onConnectionClick: (() -> Unit)? = {},
    val onAddSubject: () -> Unit = {},
    val onOutingClick: () -> Unit = {},
    val onNewOuting: () -> Unit = {},
)

@Composable
private fun OverTheMap(
    state: MapUiState,
    camera: MapCameraState,
    actions: MapActions,
    heading: () -> Heading?,
    modifier: Modifier,
    attribution: @Composable () -> Unit,
    onCardHeight: (Int) -> Unit,
) {
    Column(modifier.fillMaxSize().padding(Spacing.Small), Arrangement.spacedBy(Spacing.Small)) {
        StatusBar(state, actions)
        // The buttons go on the side of the hand that holds the phone.
        val parts =
            listOf<@Composable RowScope.() -> Unit>(
                {
                    Column(Modifier.weight(1f, fill = false)) {
                        ScaleBar(camera.viewport.metersPerDp, state.units, Modifier.padding(Spacing.Small))
                        attribution()
                    }
                },
                { MapButtons(camera.viewport.bearingDeg, camera::faceNorth, actions.onEvent) },
            )
        Row(Modifier.weight(1f).bottomIfItFits().fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
            (if (state.hand == Hand.RIGHT) parts else parts.reversed()).forEach { it() }
        }
        val selected = state.selected
        val cardModifier = Modifier.onSizeChanged { onCardHeight(it.height) }
        if (selected != null) {
            val isFollowed = selected.id == state.choices.followed
            SubjectCard(selected, isFollowed, state.units, heading, actions.onEvent, cardModifier)
        } else if (state.explainsLocation) {
            LocationCard(actions.onAllowLocation, { actions.onEvent(MapUiEvent.LocationDeclined) }, cardModifier)
        }
    }
}

/** At the bottom of the free room. A card comes first: what does not fit above it is not there until it closes. */
private fun Modifier.bottomIfItFits() =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        layout(placeable.width, constraints.maxHeight) {
            val room = constraints.maxHeight - placeable.height
            if (room >= 0) placeable.place(0, room)
        }
    }

private const val MAX_LIST_FRACTION = 0.6f
private const val BIG_PEEK_FRACTION = 0.3f
private val TOP_BAR_HEIGHT = 56.dp
private val MIN_MAP_HEIGHT = 64.dp
