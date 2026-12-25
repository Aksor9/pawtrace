package org.pawtrace.feature.map.places

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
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
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.rememberMapCameraState
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.feature.map.R

/** @param id the zone to edit, or `null` for a new one. */
@Composable
fun EditZoneRoute(
    id: GeofenceId?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = EditPlaceRoute(PlaceKind.ZONE, id?.value, onClose, modifier)

/** @param id the marker to edit, or `null` for a new one. */
@Composable
fun EditMarkerRoute(
    id: MarkerId?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = EditPlaceRoute(PlaceKind.MARKER, id?.value, onClose, modifier)

@Composable
internal fun EditPlaceRoute(
    kind: PlaceKind,
    id: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    camera: MapCameraState = rememberMapCameraState(),
    viewModel: EditPlaceViewModel =
        hiltViewModel<EditPlaceViewModel, EditPlaceViewModel.Factory> { it.create(kind, id) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    val placement = rememberPlacement()
    var question by remember { mutableStateOf<Question?>(null) }
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }

    val form = state as? EditPlaceUiState.Form
    val isChanged = form != null && (form.isChanged || (placement.isMoved && form.draft.isInTheMiddle))
    val leave = { if (isChanged) question = Question.DISCARD else onClose() }
    BackHandler(enabled = isChanged, onBack = leave)
    val actions = EditPlaceActions(viewModel::onEvent, leave) { question = Question.DELETE }
    EditPlaceScreen(kind, state, camera, placement, actions, modifier)
    question?.let { open ->
        QuestionDialog(open.text, open.yes, open.no, onClose = { question = null }) {
            if (open == Question.DELETE) viewModel.onEvent(EditPlaceUiEvent.DeleteConfirmed) else onClose()
        }
    }
}

/** What can not be undone. */
private enum class Question(
    @param:StringRes val text: Int,
    @param:StringRes val yes: Int,
    @param:StringRes val no: Int,
) {
    DISCARD(R.string.place_discard_text, R.string.place_discard, R.string.place_keep_editing),
    DELETE(R.string.place_delete_text, R.string.place_delete, R.string.place_keep),
}
