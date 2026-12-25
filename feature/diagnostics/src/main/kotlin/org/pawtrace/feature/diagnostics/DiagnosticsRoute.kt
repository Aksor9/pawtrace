package org.pawtrace.feature.diagnostics

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun DiagnosticsRoute(
    links: DiagnosticsLinks,
    modifier: Modifier = Modifier,
    viewModel: DiagnosticsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val chooseFile =
        rememberLauncherForActivityResult(CreateDocument(MIME_TYPE)) { file ->
            // Without a file, the user has changed their mind.
            if (file != null) {
                viewModel.onEvent(DiagnosticsUiEvent.FileChosen { resolver.openOutputStream(file) })
            }
        }
    val save = {
        try {
            chooseFile.launch(FILE_NAME)
        } catch (_: ActivityNotFoundException) {
            // Few phones come without the app that chooses files.
            viewModel.onEvent(DiagnosticsUiEvent.FileChosen { null })
        }
    }
    DiagnosticsScreen(state, viewModel::onEvent, save, links, modifier)
}

/** With `text/plain`, Android would add `.txt` to the name. */
private const val MIME_TYPE = "application/octet-stream"
private const val FILE_NAME = "pawtrace.capture"
