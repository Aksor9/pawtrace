package org.pawtrace.feature.share.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.format.fileName
import org.pawtrace.core.designsystem.phone.rememberFileChooser
import org.pawtrace.core.designsystem.phone.rememberOwnerCheck
import org.pawtrace.feature.share.R

@Composable
fun BackupRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val chooseFile = rememberFileChooser(ANY_FILE) { viewModel.onEvent(BackupUiEvent.FileChosen(it)) }
    val askForFile = {
        viewModel.onEvent(BackupUiEvent.FileAsked)
        chooseFile(fileName(NAME, viewModel.now, EXTENSION))
    }
    val askWithKeys = rememberOwnerCheck(askForFile) { viewModel.onEvent(BackupUiEvent.LockMissing) }
    val reason = stringResource(R.string.backup_owner_check)
    val save = {
        // Only with a password does it have the keys (SDD §15.2).
        val hasKeys =
            (state as? BackupUiState.Ready)
                ?.password
                ?.revealText()
                .orEmpty()
                .isNotEmpty()
        if (hasKeys) askWithKeys(reason) else askForFile()
    }
    BackupScreen(state, viewModel::onEvent, save, onBack, modifier)
}

/** It is one JSON document in each line, and Android would change the extension with any other kind. */
private const val ANY_FILE = "application/octet-stream"
private const val NAME = "pawtrace backup"
private const val EXTENSION = "jsonl"
