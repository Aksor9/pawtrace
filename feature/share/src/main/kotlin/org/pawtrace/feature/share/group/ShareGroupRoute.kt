package org.pawtrace.feature.share.group

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    val chooseFile = rememberFileChooser { viewModel.onEvent(ShareGroupUiEvent.FileChosen(it)) }
    val onNoLock = { viewModel.onEvent(ShareGroupUiEvent.LockMissing) }
    val allowCode = rememberOwnerCheck({ viewModel.onEvent(ShareGroupUiEvent.CodeAllowed) }, onNoLock)
    val allowFile = rememberOwnerCheck(chooseFile, onNoLock)
    // The next one who opens the app has to show again who they are.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onEvent(ShareGroupUiEvent.CodeHidden) }
    val reason = stringResource(R.string.share_group_owner_check)
    val actions =
        ShareGroupActions(viewModel::onEvent, { allowCode(reason) }, { allowFile(reason) }, onOpenGroup, onBack)
    ShareGroupScreen(state, actions, modifier)
}

/** The user chooses where it goes, so the app needs no permission. */
@Composable
private fun rememberFileChooser(onChosen: (address: String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(CreateDocument(JSON)) { if (it != null) onChosen(it.toString()) }
    return {
        try {
            launcher.launch(FILE_NAME)
        } catch (_: ActivityNotFoundException) {
            // This phone has nothing to choose files with. It is told as a file that can not be written.
            onChosen("")
        }
    }
}

private const val JSON = "application/json"
private const val FILE_NAME = "pawtrace-group.json"
