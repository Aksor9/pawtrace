package org.pawtrace.feature.share.join

import android.Manifest
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.phone.rememberFilePicker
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
