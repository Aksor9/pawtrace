package org.pawtrace.feature.gateways

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.phone.rememberPhoneSettings

@Composable
fun GatewaysRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GatewaysViewModel = hiltViewModel(),
) = WithDialogs(viewModel) { state, actions -> GatewaysScreen(state, actions, onBack, modifier) }

/** What both screens of this module have in common. */
@Composable
internal fun WithDialogs(
    viewModel: GatewaysViewModel,
    screen: @Composable (GatewaysUiState, GatewaysActions) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<GatewaysDialog?>(null) }
    val change = rememberPhoneSettings()
    val solve = { action: SuggestedAction, retry: GatewaysUiEvent -> change(action) { viewModel.onEvent(retry) } }
    screen(state, GatewaysActions(viewModel::onEvent, solve, { dialog = it }))
    dialog?.let { open -> GatewaysDialog(open, state.usualPort, viewModel::onEvent) { dialog = null } }
}
