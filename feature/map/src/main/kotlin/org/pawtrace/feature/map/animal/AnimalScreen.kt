package org.pawtrace.feature.map.animal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.CollarActions
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.map.R

@Composable
fun AnimalRoute(
    id: SubjectId,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AnimalViewModel = hiltViewModel<AnimalViewModel, AnimalViewModel.Factory> { it.create(id.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val heading = viewModel.heading.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    AnimalScreen(state, viewModel::onEvent, onClose, modifier) { heading.value }
}

@Composable
internal fun AnimalScreen(
    state: AnimalUiState,
    onEvent: (AnimalUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    heading: () -> Heading? = { null },
) = Column(modifier) {
    val content = state as? AnimalUiState.Content
    TitleBar(
        content
            ?.sight
            ?.status
            ?.subject
            ?.name
            .orEmpty(),
        onBack = onBack,
    )
    if (content == null) SkeletonList() else Content(content, onEvent, heading)
}

@Composable
private fun Content(
    state: AnimalUiState.Content,
    onEvent: (AnimalUiEvent) -> Unit,
    heading: () -> Heading?,
) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
) {
    val sight = state.sight
    LastSeen(sight, state.units)
    FromHere(sight, state.units, heading)
    val controls = sight.controls
    if (controls == null) {
        Text(stringResource(R.string.animal_no_collar))
    } else {
        CollarActions(
            controls,
            sight.now,
            onRequestPosition = { onEvent(AnimalUiEvent.PositionRequested) },
            onRing = { onEvent(AnimalUiEvent.RingRequested) },
        )
    }
    state.problem?.let { problem -> Problem(problem.error) { onEvent(problem.request) } }
    if (sight.track.size > 1) TrackSketch(sight, state.trackDuration)
}
