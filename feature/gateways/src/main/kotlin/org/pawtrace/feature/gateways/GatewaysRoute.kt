package org.pawtrace.feature.gateways

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.PinDialog
import org.pawtrace.core.designsystem.phone.rememberOwnerCheck
import org.pawtrace.core.designsystem.phone.rememberPhoneSettings
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.designsystem.R as DesignR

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
    screen(state, GatewaysActions(viewModel::onEvent, solve, { dialog = it }, rememberPinQuestion(viewModel::onEvent)))
    state.pin?.let { pin -> PinDialog(pin.name, pin.answer) { viewModel.onEvent(GatewaysUiEvent.PinHidden) } }
    dialog?.let { open -> GatewaysDialog(open, state.usualPort, viewModel::onEvent) { dialog = null } }
}

@Composable
private fun rememberPinQuestion(onEvent: (GatewaysUiEvent) -> Unit): (GatewayId) -> Unit {
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    val answer: (Boolean) -> Unit = { isOwner ->
        asked?.let { onEvent(GatewaysUiEvent.PinAsked(GatewayId(it), isOwner)) }
    }
    val askOwner = rememberOwnerCheck(onConfirmed = { answer(true) }, onNoLock = { answer(false) })
    // The next one who opens the app has to show again who they are.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onEvent(GatewaysUiEvent.PinHidden) }
    val reason = stringResource(DesignR.string.pin_owner_check)
    return { id ->
        asked = id.value
        askOwner(reason)
    }
}
