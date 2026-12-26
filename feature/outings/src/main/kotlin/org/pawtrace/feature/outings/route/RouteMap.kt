package org.pawtrace.feature.outings.route

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.activity.OutingRoutes
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.mapui.MapAttribution
import org.pawtrace.core.mapui.OfflineMap
import org.pawtrace.core.mapui.ScaleBar
import org.pawtrace.core.mapui.camera.rememberMapCameraState
import org.pawtrace.core.mapui.camera.rememberOpenMaps
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.mapui.content.toLines
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.Subject
import org.pawtrace.feature.outings.R
import org.pawtrace.core.designsystem.R as DesignR

/** What the map shows, for those who do not see it. */
@Composable
internal fun routesText(names: List<String>): String =
    if (names.isEmpty()) {
        stringResource(R.string.route_map_empty)
    } else {
        stringResource(R.string.route_map, names.joinToString())
    }

/**
 * Where they went.
 *
 * @param lines the last ones go over the others.
 * @param names of whom they are, for those who do not see the map.
 * @param over what else the map shows.
 */
@Composable
internal fun RouteMap(
    lines: List<TrackLine>,
    names: List<String>,
    regions: List<OfflineRegion>,
    units: Units,
    modifier: Modifier = Modifier,
    over: MapContent = MapContent(),
    description: String = routesText(names),
) = Box(modifier.clipToBounds()) {
    val camera = rememberMapCameraState()
    val places = lines.flatMap { it.points } + over.dots.map { it.position }
    var isPlaced by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(places.isNotEmpty()) {
        // Once: the user can be looking at some other place, and an active outing goes on.
        if (!isPlaced && places.isNotEmpty()) camera.fit(places)
        isPlaced = isPlaced || places.isNotEmpty()
    }
    val open = rememberOpenMaps(camera, regions)
    OfflineMap(
        camera,
        description,
        Modifier.fillMaxSize(),
        over.copy(tracks = lines),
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

/** Those of everybody. The user is grey, and goes under the animals. */
@Composable
internal fun rememberRouteLines(
    routes: OutingRoutes?,
    subjects: List<Subject>,
): List<TrackLine> {
    val you = stringResource(R.string.summary_you)
    val grey = MaterialTheme.colorScheme.outline
    return remember(routes, subjects, you, grey) {
        routes?.user?.toLines(you, grey).orEmpty() +
            subjects.flatMap { subject ->
                routes
                    ?.animals
                    ?.get(subject.id)
                    ?.toLines(subject.name, Color(subject.color.value))
                    .orEmpty()
            }
    }
}
