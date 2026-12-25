package org.pawtrace.feature.outings.replay

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.SubjectMarker
import org.pawtrace.core.mapui.content.UserMarker
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.ReplayLinks
import org.pawtrace.feature.outings.route.MapAndDetails
import org.pawtrace.feature.outings.route.RouteMap
import org.pawtrace.feature.outings.route.rememberRouteLines

@Composable
fun ReplayRoute(
    outing: OutingId,
    links: ReplayLinks,
    modifier: Modifier = Modifier,
    viewModel: ReplayViewModel = hiltViewModel<ReplayViewModel, ReplayViewModel.Factory> { it.create(outing.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(links.onClose)
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    LifecycleStartEffect(viewModel) { onStopOrDispose { viewModel.onEvent(ReplayUiEvent.Left) } }
    ReplayScreen(state, viewModel::onEvent, links, modifier)
}

@Composable
internal fun ReplayScreen(
    state: ReplayUiState,
    onEvent: (ReplayUiEvent) -> Unit,
    links: ReplayLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.replay_title), onBack = links.onClose)
    when (state) {
        is ReplayUiState.Loading -> SkeletonList()
        is ReplayUiState.Content -> Content(state, onEvent, links)
    }
}

@Composable
private fun Content(
    state: ReplayUiState.Content,
    onEvent: (ReplayUiEvent) -> Unit,
    links: ReplayLinks,
) = MapAndDetails(map = { Scene(state, it) }) {
    TimeBar(state, onEvent)
    Player(state, onEvent)
    Column {
        state.animals.forEach { animal ->
            AnimalRow(animal, state.units) { onEvent(ReplayUiEvent.AnimalToggled(animal.subject.id)) }
        }
    }
    PartOfIt(state, onEvent)
    SecondaryActionLarge(
        stringResource(R.string.summary_export),
        { links.onExport(state.part.takeUnless { state.isWhole }) },
        Modifier.fillMaxWidth(),
    )
}

/** The routes stay, and those who made them move over them. */
@Composable
private fun Scene(
    state: ReplayUiState.Content,
    modifier: Modifier,
) {
    val subjects = state.animals.map { it.subject }
    val lines = rememberRouteLines(state.routes, subjects)
    val names = lines.mapNotNull { it.name }.distinct().reversed()
    val markers = state.animals.filter { it.isShown }.mapNotNull { it.toMarker() }
    val now = MapContent(markers, user = state.user?.let { UserMarker(it) })
    RouteMap(lines, names, state.regions, state.units, modifier, now)
}

@Composable
private fun ReplayAnimal.toMarker(): SubjectMarker? =
    place?.let {
        SubjectMarker(
            id = subject.id,
            name = subject.name,
            iconKey = subject.iconKey,
            color = Color(subject.color.value),
            position = it.point.position,
            freshness = it.freshness,
            age = ageText(it.age),
        )
    }
