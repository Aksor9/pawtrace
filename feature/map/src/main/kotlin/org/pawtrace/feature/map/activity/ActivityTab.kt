package org.pawtrace.feature.map.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.map.R
import org.pawtrace.core.designsystem.R as DesignR

@Composable
internal fun ActivityTab(
    id: SubjectId,
    onOpenOuting: (OutingId) -> Unit,
    viewModel: AnimalActivityViewModel =
        hiltViewModel<AnimalActivityViewModel, AnimalActivityViewModel.Factory> { it.create(id.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ActivityTab(state, viewModel::onEvent, onOpenOuting, viewModel::routeIn)
}

/** @param routeIn where the animal went in an outing. `null` if nobody knows. */
@Composable
internal fun ActivityTab(
    state: AnimalActivityUiState,
    onEvent: (AnimalActivityUiEvent) -> Unit,
    onOpenOuting: (OutingId) -> Unit,
    routeIn: suspend (OutingId) -> ActivityRoute?,
) {
    if (state !is AnimalActivityUiState.Content) {
        SkeletonList()
    } else if (state.outings.isEmpty()) {
        EmptyState(
            stringResource(R.string.activity_empty_title),
            stringResource(R.string.activity_empty_text, state.subject.name),
            icon = painterResource(DesignR.drawable.ic_route),
        )
    } else {
        val color = Color(state.subject.color.value)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = Spacing.Medium)) {
            item { PeriodCard(state.periods, color, state.units, onEvent) }
            title(R.string.activity_records)
            items(state.records, key = { it.kind }) { record ->
                RecordRow(record, state.units) { onOpenOuting(record.by.outing.id) }
            }
            title(R.string.activity_all)
            items(state.outings, key = { it.outing.id.value }) { one ->
                OutingRow(one, state.subject.name, color, state.units, routeIn) { onOpenOuting(one.outing.id) }
            }
            item {
                Text(
                    stringResource(R.string.activity_minimum),
                    Modifier.inset(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun LazyListScope.title(text: Int) =
    item {
        Text(
            stringResource(text),
            Modifier.inset().semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
    }
