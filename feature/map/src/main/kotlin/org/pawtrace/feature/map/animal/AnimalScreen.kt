package org.pawtrace.feature.map.animal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.CollarActions
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SearchControl
import org.pawtrace.core.designsystem.component.SearchQuestionSheet
import org.pawtrace.core.designsystem.component.SharePosition
import org.pawtrace.core.designsystem.component.SignalMeter
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.map.R
import org.pawtrace.feature.map.activity.ActivityTab
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun AnimalRoute(
    id: SubjectId,
    links: AnimalLinks,
    modifier: Modifier = Modifier,
    viewModel: AnimalViewModel = hiltViewModel<AnimalViewModel, AnimalViewModel.Factory> { it.create(id.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val heading = viewModel.heading.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(links.onClose)
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    AnimalScreen(
        state,
        viewModel::onEvent,
        links.onNavigate,
        links.onClose,
        modifier,
        activity = { ActivityTab(id, links.onOpenOuting) },
    ) { heading.value }
    SearchQuestionSheet((state as? AnimalUiState.Content)?.question) {
        viewModel.onEvent(AnimalUiEvent.SearchRequested(it))
    }
}

@Composable
internal fun AnimalScreen(
    state: AnimalUiState,
    onEvent: (AnimalUiEvent) -> Unit,
    onNavigate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    activity: @Composable () -> Unit = {},
    heading: () -> Heading? = { null },
) = Column(modifier) {
    val content = state as? AnimalUiState.Content
    val status = content?.sight?.status
    TitleBar(
        status?.subject?.name.orEmpty(),
        onBack = onBack,
        actions = { status?.position?.let { SharePosition(status.subject.name, it.fix) } },
    )
    var isActivity by rememberSaveable { mutableStateOf(false) }
    PrimaryTabRow(if (isActivity) 1 else 0) {
        Section(R.string.animal_now, isChosen = !isActivity) { isActivity = false }
        Section(R.string.animal_activity, isChosen = isActivity) { isActivity = true }
    }
    if (isActivity) {
        activity()
    } else if (content == null) {
        SkeletonList()
    } else {
        Content(content, onEvent, onNavigate, heading)
    }
}

@Composable
private fun Section(
    @StringRes name: Int,
    isChosen: Boolean,
    onChoose: () -> Unit,
) = Tab(isChosen, onChoose, text = { Text(stringResource(name)) })

@Composable
private fun Content(
    state: AnimalUiState.Content,
    onEvent: (AnimalUiEvent) -> Unit,
    onNavigate: () -> Unit,
    heading: () -> Heading?,
) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
) {
    val sight = state.sight
    LastSeen(sight, state.units)
    FromHere(sight, state.units, heading)
    sight.status.position?.let { Coordinates(it.fix.position, state.coordinates) }
    if (sight.status.position != null) {
        ActionButtonLarge(
            stringResource(DesignR.string.navigate),
            onNavigate,
            Modifier.fillMaxWidth(),
            painterResource(DesignR.drawable.ic_navigate),
        )
    }
    SearchControl(sight) { onEvent(AnimalUiEvent.SearchRequested(it)) }
    sight.signal?.let { SignalMeter(it, sight.now) }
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
