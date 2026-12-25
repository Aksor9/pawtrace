package org.pawtrace.feature.provisioning.access

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.model.NodeNum

@Composable
fun CollarAccessRoute(
    collar: NodeNum,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CollarAccessViewModel =
        hiltViewModel<CollarAccessViewModel, CollarAccessViewModel.Factory> { it.create(collar.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollarAccessScreen(state, viewModel::onEvent, onBack, modifier)
}
