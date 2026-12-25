package org.pawtrace.feature.outings.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.SectionTitle
import kotlin.time.Duration

/** @param onExport takes the positions of the outing to a file. */
@Composable
fun SummaryRoute(
    id: OutingId,
    onExport: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SummaryViewModel = hiltViewModel<SummaryViewModel, SummaryViewModel.Factory> { it.create(id.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    var isAsking by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    SummaryScreen(state, onClose, onExport, onDelete = { isAsking = true }, modifier)
    if (isAsking) {
        QuestionDialog(
            R.string.summary_delete_text,
            R.string.summary_delete,
            R.string.summary_keep,
            onClose = { isAsking = false },
        ) { viewModel.onEvent(SummaryUiEvent.DeleteConfirmed) }
    }
}

@Composable
internal fun SummaryScreen(
    state: SummaryUiState,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val content = state as? SummaryUiState.Content
    TitleBar(content?.summary?.outing?.name ?: stringResource(R.string.summary_title), onBack = onBack)
    if (content == null) SkeletonList() else Content(content, onExport, onDelete)
}

@Composable
private fun Content(
    state: SummaryUiState.Content,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
) {
    val summary = state.summary
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
        Text(durationText(state.duration), style = MaterialTheme.typography.headlineMedium)
        Text(summary.outing.periodText())
    }
    if (summary.outing.isActive) Notice(stringResource(R.string.summary_active))
    if (summary.interruption > Duration.ZERO) {
        Notice(stringResource(R.string.summary_interruption, durationText(summary.interruption)))
    }
    summary.animals.forEach { AnimalCard(it, state.units) }
    if (summary.animals.any { it.route.fixes > 1 }) {
        Text(
            stringResource(R.string.summary_minimum),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Alerts(summary.alerts, state)
    if (summary.animals.any { it.route.fixes > 0 }) {
        SecondaryActionLarge(stringResource(R.string.summary_export), onExport, Modifier.fillMaxWidth())
    }
    state.error?.let { error -> Problem(error) { onDelete() } }
    // Until it ends, the way out is to end it.
    if (!summary.outing.isActive) {
        TextButton(onDelete, Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical)) {
            Text(stringResource(R.string.summary_delete), color = MaterialTheme.colorScheme.error)
        }
    }
}

/** The day, with the times. The end has its day too if it is another one. */
@Composable
private fun Outing.periodText(): String {
    val context = LocalContext.current
    val day = context.dayText(startedAt)
    val start = context.momentText(startedAt, startedAt)
    val end = endedAt ?: return stringResource(R.string.summary_since, day, start)
    return stringResource(R.string.summary_period, day, start, context.momentText(end, startedAt))
}
