package org.pawtrace.feature.alerts.list

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.feature.alerts.AlertsLinks

@Composable
fun AlertsRoute(
    links: AlertsLinks,
    modifier: Modifier = Modifier,
    viewModel: AlertsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onEvent(AlertsUiEvent.Returned)
        onPauseOrDispose {}
    }
    AlertsScreen(state, viewModel::onEvent, links, modifier)
}
