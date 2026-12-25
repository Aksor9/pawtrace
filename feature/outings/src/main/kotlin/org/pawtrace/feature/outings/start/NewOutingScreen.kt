package org.pawtrace.feature.outings.start

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.NumberField
import org.pawtrace.core.designsystem.component.OutingModeQuestionSheet
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.phone.rememberNotificationRequest
import org.pawtrace.core.designsystem.phone.rememberPhoneSettings
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.outing.CheckLight
import org.pawtrace.core.domain.outing.Checklist
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.outings.NewOutingLinks
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.SectionTitle
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun NewOutingRoute(
    links: NewOutingLinks,
    modifier: Modifier = Modifier,
    viewModel: NewOutingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val leave by rememberUpdatedState(links.onStarted)
    val change = rememberPhoneSettings()
    val askForNotifications = rememberNotificationRequest()
    LaunchedEffect(viewModel) { viewModel.effects.collect { leave() } }
    LifecycleResumeEffect(viewModel) {
        viewModel.onEvent(NewOutingUiEvent.Returned)
        onPauseOrDispose {}
    }
    OutingModeQuestionSheet(state.question?.cost) { viewModel.onEvent(NewOutingUiEvent.OutingModeAnswered(it)) }
    val usualName = LocalContext.current.dayText(state.today)
    NewOutingScreen(
        state,
        viewModel::onEvent,
        links,
        onSolve = { action -> change(action) { viewModel.onEvent(NewOutingUiEvent.Returned) } },
        // Whatever the answer is, the outing starts: the list has already said what is lost.
        onStart = { askForNotifications { viewModel.onEvent(NewOutingUiEvent.StartClicked(usualName)) } },
        modifier,
    )
}

@Composable
internal fun NewOutingScreen(
    state: NewOutingUiState,
    onEvent: (NewOutingUiEvent) -> Unit,
    links: NewOutingLinks,
    onSolve: (SuggestedAction) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.imePadding()) {
    TitleBar(stringResource(R.string.outings_new), onBack = links.onBack)
    val checklist = state.checklist
    if (checklist == null) {
        SkeletonList()
    } else {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = Spacing.Small),
            Arrangement.spacedBy(Spacing.Small),
        ) {
            Goers(checklist, state, onEvent, links.onAddSubject)
            SectionTitle(R.string.new_outing_needs)
            Needs(checklist, links, onSolve)
            Details(state, onEvent)
        }
        Start(state, onStart) {
            if (it == SuggestedAction.OPEN_OUTING) links.onBack() else onEvent(NewOutingUiEvent.Retried)
        }
    }
}

@Composable
private fun Goers(
    checklist: Checklist,
    state: NewOutingUiState,
    onEvent: (NewOutingUiEvent) -> Unit,
    onAdd: () -> Unit,
) = Column {
    SectionTitle(R.string.new_outing_who)
    checklist.animals.forEach { animal ->
        val id = animal.status.subject.id
        AnimalItem(
            animal,
            goes = id in state.goers,
            onChange = { onEvent(NewOutingUiEvent.AnimalChecked(id, it)) },
            onOutingMode = { onEvent(NewOutingUiEvent.OutingModeSwitched(id, it)) },
        )
    }
    if (checklist.animals.isEmpty()) {
        Box(Modifier.padding(horizontal = Spacing.Medium)) {
            Warning(
                stringResource(R.string.new_outing_no_animals),
                stringResource(R.string.new_outing_add_animal),
                onAdd,
            )
        }
    }
}

/** All of it can stay as it is. */
@Composable
private fun Details(
    state: NewOutingUiState,
    onEvent: (NewOutingUiEvent) -> Unit,
) = Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
    val usualName = LocalContext.current.dayText(state.today)
    OutlinedTextField(
        state.name,
        { onEvent(NewOutingUiEvent.NameChanged(it)) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.new_outing_name)) },
        supportingText = { Text(stringResource(R.string.new_outing_name_help, usualName)) },
        singleLine = true,
    )
    Text(stringResource(R.string.new_outing_previous))
    NumberField(
        state.previous,
        stringResource(R.string.new_outing_previous_label),
        Defaults.OUTING_INCLUDE_PREVIOUS_MIN.range,
        isWrong = state.previousMin == null,
        Modifier.fillMaxWidth(),
    ) { onEvent(NewOutingUiEvent.PreviousChanged(it)) }
}

/** Always in sight, with the reason if the outing can not start. */
@Composable
private fun Start(
    state: NewOutingUiState,
    onStart: () -> Unit,
    onSolve: (SuggestedAction) -> Unit,
) = Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    val error = state.error
    val isMissing = state.light == CheckLight.RED
    if (error != null) {
        Problem(error, onSolve)
    } else {
        val advice =
            when {
                state.goers.isEmpty() -> R.string.new_outing_nobody
                isMissing -> R.string.new_outing_missing
                state.light == CheckLight.YELLOW -> R.string.new_outing_almost
                else -> R.string.new_outing_ready
            }
        Text(stringResource(advice))
    }
    ActionButtonLarge(
        stringResource(if (isMissing) R.string.new_outing_start_anyway else R.string.new_outing_start),
        onStart,
        Modifier.fillMaxWidth(),
        icon = painterResource(DesignR.drawable.ic_route),
        enabled = state.canStart,
    )
}
