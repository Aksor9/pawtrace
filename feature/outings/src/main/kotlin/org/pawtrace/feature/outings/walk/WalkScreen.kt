package org.pawtrace.feature.outings.walk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.activity.RoutePoint
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.RouteCursor
import org.pawtrace.core.mapui.content.toLines
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.route.MapAndDetails
import org.pawtrace.feature.outings.route.RouteMap
import kotlin.time.Instant
import org.pawtrace.core.designsystem.R as DesignR

/** @param subject `null` for the user. */
@Composable
fun WalkRoute(
    outing: OutingId,
    subject: SubjectId?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WalkViewModel =
        hiltViewModel<WalkViewModel, WalkViewModel.Factory> { it.create(outing.value, subject?.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onBack)
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    WalkScreen(state, onBack, modifier)
}

@Composable
internal fun WalkScreen(
    state: WalkUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** The moment that the user looks at first. */
    start: Instant? = null,
) = Column(modifier) {
    val content = state as? WalkUiState.Content
    val name = content?.subject?.name ?: stringResource(R.string.summary_you).takeIf { content != null }
    TitleBar(name.orEmpty(), onBack = onBack)
    when {
        content == null || name == null -> {
            SkeletonList()
        }

        content.route.points.size < 2 -> {
            EmptyState(
                stringResource(R.string.walk_empty_title),
                text = stringResource(R.string.walk_empty_text),
                icon = painterResource(DesignR.drawable.ic_route),
            )
        }

        else -> {
            Content(content, name, start)
        }
    }
}

@Composable
private fun Content(
    state: WalkUiState.Content,
    name: String,
    start: Instant?,
) {
    // A moment, and not a point, because in an active outing there are more every minute.
    var moment by rememberSaveable { mutableStateOf(start?.toEpochMilliseconds()) }
    val points = state.charts.points
    val point = moment?.let { time -> points.minBy { (it.time.toEpochMilliseconds() - time).let(Math::abs) } }
    val grey = MaterialTheme.colorScheme.outline
    val color = state.subject?.color?.let { Color(it.value) } ?: grey
    MapAndDetails(map = { Way(state, name, color, point, it) }) {
        Charts(state, color, point) { moment = it.toEpochMilliseconds() }
        Splits(state.splits, state.units)
    }
}

@Composable
private fun Way(
    state: WalkUiState.Content,
    name: String,
    color: Color,
    point: RoutePoint?,
    modifier: Modifier,
) {
    val you = stringResource(R.string.summary_you)
    val grey = MaterialTheme.colorScheme.outline
    val lines =
        remember(state.route, state.userRoute, name, you, color, grey) {
            state.userRoute?.toLines(you, grey).orEmpty() + state.route.toLines(name, color)
        }
    val names = lines.mapNotNull { it.name }.distinct().reversed()
    val over = MapContent(cursor = point?.let { RouteCursor(color, it.position) })
    RouteMap(lines, names, state.regions, state.units, modifier, over)
}

/** What a part of the screen is about, and what it says now. */
@Composable
internal fun Headline(
    title: String,
    value: String,
) = FlowRow(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
    horizontalArrangement = Arrangement.spacedBy(Spacing.Medium, androidx.compose.ui.Alignment.Start),
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
