package org.pawtrace.feature.settings.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ErrorState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.domain.legal.ThirdPartyWork
import org.pawtrace.feature.settings.LinkRow
import org.pawtrace.feature.settings.R

/** @param onOpenText receives the title and the name of the text. */
@Composable
fun WorksRoute(
    onOpenText: (title: String, text: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WorksViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WorksScreen(state, viewModel::load, onOpenText, onBack, modifier)
}

@Composable
internal fun WorksScreen(
    state: WorksUiState,
    onRetry: () -> Unit,
    onOpenText: (title: String, text: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.licenses_title), onBack = onBack)
    when (state) {
        is WorksUiState.Loading -> {
            SkeletonList()
        }

        is WorksUiState.Failed -> {
            ErrorState(state.error, onAction = { onRetry() })
        }

        is WorksUiState.Content -> {
            LazyColumn { items(state.works) { Work(it, onOpenText) } }
        }
    }
}

@Composable
private fun Work(
    work: ThirdPartyWork,
    onOpenText: (title: String, text: String) -> Unit,
) = LinkRow(work.name, (listOfNotNull(work.version) + work.licenses).joinToString(" · ")) {
    onOpenText(work.name, work.text)
}
