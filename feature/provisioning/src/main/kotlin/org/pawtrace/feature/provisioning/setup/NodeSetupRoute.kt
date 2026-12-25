package org.pawtrace.feature.provisioning.setup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun NodeSetupRoute(
    links: NodeSetupLinks,
    modifier: Modifier = Modifier,
    viewModel: NodeSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NodeSetupScreen(state, viewModel::onEvent, links, modifier)
}
