package org.pawtrace.feature.provisioning.access

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.phone.rememberOwnerCheck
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
    val askOwner =
        rememberOwnerCheck(
            onConfirmed = { viewModel.onEvent(CollarAccessUiEvent.PinAsked(isOwner = true)) },
            onNoLock = { viewModel.onEvent(CollarAccessUiEvent.PinAsked(isOwner = false)) },
        )
    // The next one who opens the app has to show again who they are.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onEvent(CollarAccessUiEvent.PinHidden) }
    val reason = stringResource(R.string.pin_owner_check)
    CollarAccessScreen(state, viewModel::onEvent, onShowPin = { askOwner(reason) }, onBack, modifier)
}
