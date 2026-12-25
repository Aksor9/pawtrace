package org.pawtrace.feature.share.restore

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.phone.rememberFilePicker

@Composable
fun RestoreRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RestoreViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val openFile = rememberFilePicker { viewModel.onEvent(RestoreUiEvent.FileChosen(it)) }
    RestoreScreen(state, RestoreActions(viewModel::onEvent, openFile, onBack), modifier)
}
