package org.pawtrace.feature.outings.route

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.mapui.MapAttribution
import org.pawtrace.core.mapui.OfflineMap
import org.pawtrace.core.mapui.ScaleBar
import org.pawtrace.core.mapui.camera.rememberMapCameraState
import org.pawtrace.core.mapui.camera.rememberOpenMaps
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.RouteCursor
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.feature.outings.R
import org.pawtrace.core.designsystem.R as DesignR

/**
 * Where they went.
 *
 * @param lines the last ones go over the others.
 * @param names of whom they are, for those who do not see the map.
 */
@Composable
internal fun RouteMap(
    lines: List<TrackLine>,
    names: List<String>,
    regions: List<OfflineRegion>,
    units: Units,
    modifier: Modifier = Modifier,
    cursor: RouteCursor? = null,
) = Box(modifier.clipToBounds()) {
    val camera = rememberMapCameraState()
    val places = lines.flatMap { it.points }
    var isPlaced by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(lines.isNotEmpty()) {
        // Once: the user can be looking at some other place, and an active outing goes on.
        if (!isPlaced && lines.isNotEmpty()) camera.fit(places)
        isPlaced = isPlaced || lines.isNotEmpty()
    }
    val open = rememberOpenMaps(camera, regions)
    OfflineMap(
        camera,
        stringResource(R.string.route_map, names.joinToString()),
        Modifier.fillMaxSize(),
        MapContent(tracks = lines, cursor = cursor),
        open,
        canTurn = false,
    )
    Column(Modifier.align(Alignment.BottomStart).padding(Spacing.Small)) {
        ScaleBar(camera.viewport.metersPerDp, units)
        MapAttribution(open)
    }
    FilledTonalIconButton(
        { camera.fit(places) },
        Modifier.align(Alignment.BottomEnd).padding(Spacing.Small).size(TouchTarget.Minimum),
    ) { Icon(painterResource(DesignR.drawable.ic_fit), stringResource(R.string.route_fit)) }
}

/** The gaps are apart, because nobody knows what happened in them (RF-EST-03). */
internal fun ActivityRoute.toLines(
    name: String,
    color: Color,
): List<TrackLine> {
    val gaps = legs.zipWithNext { from, to -> listOf(from.last().position, to.first().position) }
    return gaps.map { TrackLine(color, it, isGap = true) } +
        legs.map { leg -> TrackLine(color, leg.map { it.position }, name = name) }
}
