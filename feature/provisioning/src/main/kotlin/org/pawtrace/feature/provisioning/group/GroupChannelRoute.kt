package org.pawtrace.feature.provisioning.group

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.phone.rememberOwnerCheck
import org.pawtrace.feature.provisioning.R

@Composable
fun GroupChannelRoute(
    links: GroupChannelLinks,
    modifier: Modifier = Modifier,
    viewModel: GroupChannelViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val askOwner =
        rememberOwnerCheck(
            onConfirmed = { viewModel.onEvent(GroupChannelUiEvent.OwnerConfirmed) },
            onNoLock = { viewModel.onEvent(GroupChannelUiEvent.LockMissing) },
        )
    // The next one who opens the app has to show again who they are.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onEvent(GroupChannelUiEvent.KeyHidden) }
    val reason = stringResource(R.string.group_owner_check)
    GroupChannelScreen(state, viewModel::onEvent, onShowKey = { askOwner(reason) }, links, modifier)
}
