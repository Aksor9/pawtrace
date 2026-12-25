package org.pawtrace.feature.navigate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.CollarActions
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SearchControl
import org.pawtrace.core.designsystem.component.SearchQuestionSheet
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SharePosition
import org.pawtrace.core.designsystem.component.SignalMeter
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.device.Compass
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun NavigateRoute(
    id: SubjectId,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NavigateViewModel = hiltViewModel<NavigateViewModel, NavigateViewModel.Factory> { it.create(id.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val compass = viewModel.compass.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    KeepScreenOn()
    NavigateScreen(state, viewModel::onEvent, onClose, modifier) { compass.value }
    SearchQuestionSheet((state as? NavigateUiState.Content)?.question) {
        viewModel.onEvent(NavigateUiEvent.SearchRequested(it))
    }
}

/** The hands of the user are busy, so the arrow has to stay in sight. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
internal fun NavigateScreen(
    state: NavigateUiState,
    onEvent: (NavigateUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    compass: () -> Compass = { Compass.Starting },
) = Column(modifier) {
    val content = state as? NavigateUiState.Content
    val status = content?.sight?.status
    TitleBar(
        status?.subject?.name.orEmpty(),
        onBack = onBack,
        actions = { status?.position?.let { SharePosition(status.subject.name, it.fix) } },
    )
    if (content == null) SkeletonList() else Content(content, onEvent, compass)
}

@Composable
private fun Content(
    state: NavigateUiState.Content,
    onEvent: (NavigateUiEvent) -> Unit,
    compass: () -> Compass,
) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
) {
    val sight = state.sight
    When(sight)
    Way(sight, compass)
    Where(sight, state.units)
    sight.signal?.let { SignalMeter(it, sight.now) }
    if (!state.isFound) Advice(sight)
    SearchControl(sight) { onEvent(NavigateUiEvent.SearchRequested(it)) }
    sight.controls?.let { controls ->
        CollarActions(
            controls,
            sight.now,
            onRequestPosition = { onEvent(NavigateUiEvent.PositionRequested) },
            onRing = { onEvent(NavigateUiEvent.RingRequested) },
        )
    }
    SecondaryActionLarge(
        stringResource(R.string.navigate_found),
        { onEvent(NavigateUiEvent.Found) },
        Modifier.fillMaxWidth(),
        painterResource(DesignR.drawable.ic_check),
    )
    if (state.isFound) {
        Text(
            stringResource(R.string.navigate_found_done),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    state.problem?.let { problem -> Problem(problem.error) { onEvent(problem.request) } }
}
