package org.pawtrace.feature.settings.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ErrorState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing

@Composable
fun TextRoute(
    title: String,
    text: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TextViewModel = hiltViewModel<TextViewModel, TextViewModel.Factory> { it.create(text) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TextScreen(title, state, viewModel::load, onBack, modifier)
}

@Composable
internal fun TextScreen(
    title: String,
    state: TextUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(title, onBack = onBack)
    when (state) {
        is TextUiState.Loading -> {
            SkeletonList()
        }

        is TextUiState.Failed -> {
            ErrorState(state.error, onAction = { onRetry() })
        }

        is TextUiState.Content -> {
            // Those of the map have hundreds of paragraphs.
            LazyColumn(
                contentPadding = PaddingValues(Spacing.Medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.Small),
            ) { items(state.paragraphs) { Text(it) } }
        }
    }
}
