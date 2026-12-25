package org.pawtrace.feature.provisioning.template

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.domain.provisioning.NodeTemplate

@Composable
fun EditTemplateRoute(
    template: NodeTemplate,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditTemplateViewModel =
        hiltViewModel<EditTemplateViewModel, EditTemplateViewModel.Factory> { it.create(template) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    EditTemplateScreen(state, viewModel::onEvent, onBack, modifier)
}
