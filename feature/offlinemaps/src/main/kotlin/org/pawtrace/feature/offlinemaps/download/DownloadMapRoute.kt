package org.pawtrace.feature.offlinemaps.download

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.mapui.camera.rememberMapCameraState

/**
 * @param onClose goes back to the list of maps, where the new download is.
 * @param onAddSource opens the form of a new source.
 */
@Composable
fun DownloadMapRoute(
    onClose: () -> Unit,
    onAddSource: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DownloadMapViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    // They stay as they were when the user comes back from the second step.
    val camera = rememberMapCameraState()
    val picker = rememberAreaPickerState()
    var dialog by remember { mutableStateOf<SourceDialog?>(null) }
    val details = state.details
    if (details == null) {
        AreaScreen(state, camera, picker, viewModel::onEvent, onClose, modifier)
    } else {
        val reopen = { viewModel.onEvent(DownloadMapUiEvent.AreaReopened) }
        BackHandler(onBack = reopen)
        val actions = DetailsActions(viewModel::onEvent, { dialog = it }, onAddSource, onBack = reopen)
        DetailsScreen(details, state.error, actions, modifier)
    }
    dialog?.let { SourceDialog(it, viewModel::onEvent) { dialog = null } }
}

internal class DetailsActions(
    val onEvent: (DownloadMapUiEvent) -> Unit,
    val openDialog: (SourceDialog) -> Unit = {},
    val onAddSource: () -> Unit = {},
    val onBack: () -> Unit = {},
)
