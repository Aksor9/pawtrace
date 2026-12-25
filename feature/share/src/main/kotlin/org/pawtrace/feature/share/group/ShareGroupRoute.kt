package org.pawtrace.feature.share.group

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.phone.rememberFileChooser
import org.pawtrace.core.designsystem.phone.rememberOwnerCheck
import org.pawtrace.feature.share.R

/** @param onOpenGroup leads to where the channel is created. */
@Composable
fun ShareGroupRoute(
    onOpenGroup: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ShareGroupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val chooseFile = rememberFileChooser(JSON) { viewModel.onEvent(ShareGroupUiEvent.FileChosen(it)) }
    val askForFile = {
        viewModel.onEvent(ShareGroupUiEvent.FileAsked)
        chooseFile(FILE_NAME)
    }
    val onNoLock = { viewModel.onEvent(ShareGroupUiEvent.LockMissing) }
    val allowCode = rememberOwnerCheck({ viewModel.onEvent(ShareGroupUiEvent.CodeAllowed) }, onNoLock)
    val allowFile = rememberOwnerCheck(askForFile, onNoLock)
    // The next one who opens the app has to show again who they are.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onEvent(ShareGroupUiEvent.CodeHidden) }
    val reason = stringResource(R.string.share_group_owner_check)
    val actions =
        ShareGroupActions(viewModel::onEvent, { allowCode(reason) }, { allowFile(reason) }, onOpenGroup, onBack)
    ShareGroupScreen(state, actions, modifier)
}

private const val JSON = "application/json"
private const val FILE_NAME = "pawtrace-group.json"
