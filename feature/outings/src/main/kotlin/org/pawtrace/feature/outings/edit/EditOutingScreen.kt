package org.pawtrace.feature.outings.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.CheckRow
import org.pawtrace.core.designsystem.component.NumberField
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.SectionTitle

@Composable
fun EditOutingRoute(
    id: OutingId,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditOutingViewModel =
        hiltViewModel<EditOutingViewModel, EditOutingViewModel.Factory> { it.create(id.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    EditOutingScreen(state, viewModel::onEvent, onClose, modifier)
}

@Composable
internal fun EditOutingScreen(
    state: EditOutingUiState,
    onEvent: (EditOutingUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.edit_outing_title), onBack = onBack)
    when (state) {
        is EditOutingUiState.Loading -> {
            SkeletonList()
        }

        is EditOutingUiState.Content -> {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Words(state, onEvent)
                Period(state, onEvent)
                Animals(state, onEvent)
            }
            Save(state, onEvent)
        }
    }
}

@Composable
private fun Words(
    state: EditOutingUiState.Content,
    onEvent: (EditOutingUiEvent) -> Unit,
) = Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    OutlinedTextField(
        state.name,
        { name -> onEvent(EditOutingUiEvent.Changed { it.copy(name = name) }) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.new_outing_name)) },
        singleLine = true,
    )
    OutlinedTextField(
        state.notes,
        { notes -> onEvent(EditOutingUiEvent.Changed { it.copy(notes = notes) }) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.edit_outing_notes)) },
    )
}

/** An outing in progress has no end yet. */
@Composable
private fun Period(
    state: EditOutingUiState.Content,
    onEvent: (EditOutingUiEvent) -> Unit,
) = Column {
    SectionTitle(R.string.edit_outing_period)
    Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        Text(stringResource(R.string.edit_outing_period_help))
        NumberField(
            state.early,
            stringResource(R.string.edit_outing_early),
            state.minutes,
            state.isEarlyWrong,
            Modifier.fillMaxWidth(),
        ) { text -> onEvent(EditOutingUiEvent.Changed { it.copy(early = text) }) }
        if (!state.outing.isActive) {
            NumberField(
                state.late,
                stringResource(R.string.edit_outing_late),
                state.minutes,
                state.isLateWrong,
                Modifier.fillMaxWidth(),
            ) { text -> onEvent(EditOutingUiEvent.Changed { it.copy(late = text) }) }
        }
        PeriodText(state)
    }
}

@Composable
private fun PeriodText(state: EditOutingUiState.Content) {
    val cut = state.cut
    if (cut != null) {
        val context = LocalContext.current
        val start = state.outing.startedAt
        val from = context.momentText(cut.from ?: start, start)
        Text(stringResource(R.string.summary_cut, from, context.momentText(cut.until ?: state.end, start)))
    } else if (!state.isEarlyWrong && !state.isLateWrong) {
        Text(stringResource(R.string.edit_outing_too_much), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Animals(
    state: EditOutingUiState.Content,
    onEvent: (EditOutingUiEvent) -> Unit,
) = Column {
    if (state.animals.isNotEmpty()) {
        SectionTitle(R.string.edit_outing_who)
        Text(stringResource(R.string.edit_outing_who_help), Modifier.padding(horizontal = Spacing.Medium))
    }
    state.animals.forEach { animal ->
        CheckRow(animal.name, isChecked = animal.id !in state.leftOut) {
            onEvent(EditOutingUiEvent.AnimalChecked(animal.id, it))
        }
    }
}

@Composable
private fun Save(
    state: EditOutingUiState.Content,
    onEvent: (EditOutingUiEvent) -> Unit,
) = Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    val usualName = LocalContext.current.dayText(state.outing.startedAt)
    val save = { onEvent(EditOutingUiEvent.SaveClicked(usualName)) }
    state.error?.let { error -> Problem(error) { save() } }
    ActionButtonLarge(
        stringResource(R.string.edit_outing_save),
        save,
        Modifier.fillMaxWidth(),
        enabled = state.cut != null,
    )
}
