package org.pawtrace.feature.outings.card

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.format.altitudeText
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.preciseSpeedText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.mapui.MapAttribution
import org.pawtrace.core.mapui.OfflineMap
import org.pawtrace.core.mapui.RouteShape
import org.pawtrace.core.mapui.ScaleBar
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.rememberOpenMaps
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.route.rememberRouteLines
import org.pawtrace.feature.outings.route.routesText
import org.pawtrace.feature.outings.summary.Compared
import org.pawtrace.feature.outings.summary.compared

/**
 * All that the image has. It is for other people, so it does not follow the theme or the size of the letters of
 * this phone.
 */
@Composable
internal fun OutingCard(
    state: CardUiState.Content,
    camera: MapCameraState,
    still: ImageBitmap?,
    modifier: Modifier = Modifier,
) = PawTraceTheme(ThemeMode.LIGHT) {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
        // Its letters are dark too, whatever those around it are.
        Surface(modifier) { Contents(state, camera, still) }
    }
}

@Composable
private fun Contents(
    state: CardUiState.Content,
    camera: MapCameraState,
    still: ImageBitmap?,
) = Column {
    val compared = state.summary.compared()
    val lines = rememberRouteLines(state.map.routes, state.summary.animals.map { it.subject })
    val description = routesText(compared.map { it.name })
    val frame = Modifier.fillMaxWidth().aspectRatio(WIDTH_TO_HEIGHT)
    if (state.showsPlace) {
        Place(lines, description, state.map.regions, state.units, camera, still, frame)
    } else {
        RouteShape(lines, description, frame.background(MaterialTheme.colorScheme.background))
    }
    Figures(state, compared)
}

@Composable
private fun Place(
    lines: List<TrackLine>,
    description: String,
    regions: List<OfflineRegion>,
    units: Units,
    camera: MapCameraState,
    still: ImageBitmap?,
    modifier: Modifier,
) = Box(modifier) {
    LaunchedEffect(lines) { camera.fit(lines.flatMap { it.points }) }
    val open = rememberOpenMaps(camera, regions)
    OfflineMap(camera, description, Modifier.fillMaxSize(), MapContent(tracks = lines), open, canTurn = false)
    if (still != null) Image(still, contentDescription = null, Modifier.matchParentSize())
    Column(Modifier.align(Alignment.BottomStart).padding(Spacing.Small)) {
        ScaleBar(camera.viewport.metersPerDp, units)
        MapAttribution(open)
    }
    // A finger moves the screen, and not the map.
    Box(Modifier.matchParentSize().pointerInput(Unit) {})
}

@Composable
private fun Figures(
    state: CardUiState.Content,
    compared: List<Compared>,
) = Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    val outing = state.summary.outing
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Text(outing.name, style = MaterialTheme.typography.headlineSmall)
        // An outing without a name has that of its day.
        val day = LocalContext.current.dayText(outing.startedAt).takeIf { it != outing.name }
        Text(listOfNotNull(day, durationText(state.summary.duration).unbroken()).joinToString(" · "), color = quiet)
    }
    compared.forEach {
        HorizontalDivider()
        Person(it, state.units)
    }
    HorizontalDivider()
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        val small = MaterialTheme.typography.labelMedium
        Text(stringResource(R.string.card_minimum), color = quiet, style = small)
        Text(stringResource(R.string.card_app), color = quiet, style = small)
    }
}

@Composable
private fun Person(
    person: Compared,
    units: Units,
) = Column(Modifier.semantics(mergeDescendants = true) {}) {
    val style = MaterialTheme.typography.titleMedium
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = person.subject?.let { Color(it.color.value) } ?: MaterialTheme.colorScheme.outline
        Box(Modifier.size(DOT).background(color, CircleShape))
        Text(person.name, Modifier.weight(1f), style = style)
        Text(distanceText(person.stats.distanceM, units), style = style)
    }
    FlowRow(
        Modifier.padding(start = DOT + Spacing.Small),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        person.stats.figures(units).forEach { (label, value) ->
            Text("$label $value".unbroken(), color = quiet, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Those that are known. */
@Composable
private fun ActivityStats.figures(units: Units): List<Pair<String, String>> =
    listOfNotNull(
        stringResource(R.string.summary_moving_time) to durationText(movingTime),
        maxSpeedKmh?.let { stringResource(R.string.summary_max_speed) to preciseSpeedText(it, units) },
        climb?.let { stringResource(R.string.summary_gain) to altitudeText(it.gainM, units) },
    )

/** A number and its unit stay on the same line. */
private fun String.unbroken() = replace(' ', NO_BREAK_SPACE)

private const val NO_BREAK_SPACE = '\u00A0'
private const val WIDTH_TO_HEIGHT = 4 / 3f
private val DOT = 12.dp
