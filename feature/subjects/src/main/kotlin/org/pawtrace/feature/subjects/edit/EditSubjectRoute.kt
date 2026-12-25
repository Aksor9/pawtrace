package org.pawtrace.feature.subjects.edit

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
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
import org.pawtrace.core.designsystem.component.OutingModeQuestionSheet
import org.pawtrace.core.model.SubjectId

/**
 * @param id the animal to edit, or `null` for a new one.
 * @param onClose goes back to where the user was.
 * @param onEditSpecies opens the catalogue of species.
 */
@Composable
fun EditSubjectRoute(
    id: SubjectId?,
    onClose: () -> Unit,
    onEditSpecies: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditSubjectViewModel =
        hiltViewModel<EditSubjectViewModel, EditSubjectViewModel.Factory> { it.create(id?.value) },
) {
    val pickPhoto = rememberPhotoPicker { viewModel.onEvent(EditSubjectUiEvent.PhotoPicked(it)) }
    EditSubjectForm(viewModel, onClose, onEditSpecies, pickPhoto, modifier)
}

/** The screen with its dialogs, and without the picker of Android, which the tests do not have. */
@Composable
internal fun EditSubjectForm(
    viewModel: EditSubjectViewModel,
    onClose: () -> Unit,
    onEditSpecies: () -> Unit,
    onPickPhoto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    var dialog by remember { mutableStateOf<EditSubjectDialog?>(null) }
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }

    val isChanged = (state as? EditSubjectUiState.Form)?.isChanged == true
    val leave = { if (isChanged) dialog = EditSubjectDialog.Discard else onClose() }
    BackHandler(enabled = isChanged, onBack = leave)
    EditSubjectScreen(
        state,
        EditSubjectActions(viewModel::onEvent, leave, onPickPhoto) { dialog = it },
        modifier,
    )
    val form = state as? EditSubjectUiState.Form
    OutingModeQuestionSheet(form?.outingModeCost) { viewModel.onEvent(EditSubjectUiEvent.OutingModeAnswered(it)) }
    val open = dialog
    if (form != null && open != null) {
        EditSubjectDialog(open, form, DialogActions(viewModel::onEvent, onClose, onEditSpecies)) { dialog = null }
    }
}

/** What the parts of the form can do. */
internal class EditSubjectActions(
    val onEvent: (EditSubjectUiEvent) -> Unit,
    val onBack: () -> Unit,
    val onPickPhoto: () -> Unit,
    val openDialog: (EditSubjectDialog) -> Unit,
)

/** The app sees only the picture that the user chooses, so it needs no permission. */
@Composable
private fun rememberPhotoPicker(onPicked: (String) -> Unit): () -> Unit {
    val launcher =
        rememberLauncherForActivityResult(PickVisualMedia()) { uri -> if (uri != null) onPicked(uri.toString()) }
    return {
        try {
            launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            // This phone has nothing to choose files with. It is told as a picture that can not be opened.
            onPicked("")
        }
    }
}
