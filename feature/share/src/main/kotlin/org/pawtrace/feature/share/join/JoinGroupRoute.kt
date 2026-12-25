package org.pawtrace.feature.share.join

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.phone.rememberPhoneSettings

@Composable
fun JoinGroupRoute(
    links: JoinGroupLinks,
    modifier: Modifier = Modifier,
    viewModel: JoinGroupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val phone = rememberPhoneSettings()
    val scan = {
        phone(SuggestedAction.ALLOW_CAMERA) {
            val isAllowed = context.checkSelfPermission(Manifest.permission.CAMERA) == PERMISSION_GRANTED
            viewModel.onEvent(JoinGroupUiEvent.ScanClicked(isAllowed))
        }
    }
    val openFile = rememberFilePicker { viewModel.onEvent(JoinGroupUiEvent.FileChosen(it)) }
    JoinGroupScreen(state, JoinGroupActions(viewModel::onEvent, scan, openFile, links), modifier)
}

/** The app sees only the file that the user chooses, so it needs no permission. */
@Composable
private fun rememberFilePicker(onPicked: (address: String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) onPicked(it.toString()) }
    return {
        try {
            // The apps with which people send files often forget what kind they are.
            launcher.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            // This phone has nothing to choose files with. It is told as a file that is not there.
            onPicked("")
        }
    }
}
