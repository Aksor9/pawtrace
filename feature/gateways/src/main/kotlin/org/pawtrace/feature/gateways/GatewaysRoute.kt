package org.pawtrace.feature.gateways

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun GatewaysRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GatewaysViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<GatewaysDialog?>(null) }
    val solve = rememberPhoneSettings(viewModel::onEvent)
    GatewaysScreen(state, GatewaysActions(viewModel::onEvent, solve, { dialog = it }, onBack), modifier)
    dialog?.let { open -> GatewaysDialog(open, state.usualPort, viewModel::onEvent) { dialog = null } }
}
