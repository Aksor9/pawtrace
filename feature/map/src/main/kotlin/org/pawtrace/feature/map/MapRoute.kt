package org.pawtrace.feature.map

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.pawtrace.core.designsystem.component.SearchQuestionSheet
import org.pawtrace.core.designsystem.phone.KeepScreenOn
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.rememberMapCameraState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapRoute(
    links: MapLinks,
    modifier: Modifier = Modifier,
    viewModel: MapViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val heading = viewModel.heading.collectAsStateWithLifecycle()
    val camera = rememberMapCameraState()
    val sheet = rememberBottomSheetScaffoldState()
    val messages = rememberMessages(sheet)
    val scope = rememberCoroutineScope()
    var isChoosingLayers by rememberSaveable { mutableStateOf(false) }
    val askForLocation = rememberLocationRequest(messages) { viewModel.onEvent(MapUiEvent.PermissionAnswered) }
    LaunchedEffect(viewModel, camera, sheet) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is MapUiEffect.OpenAnimal -> links.onOpenAnimal(effect.id)
                is MapUiEffect.OpenList -> launch { sheet.bottomSheetState.expand() }
                is MapUiEffect.CloseList -> launch { sheet.bottomSheetState.partialExpand() }
                is MapUiEffect.AskForLocation -> askForLocation()
                is MapUiEffect.LocationIsOff -> launch { messages.locationIsOff() }
                is MapUiEffect.LocationIsUnknown -> launch { messages.locationIsUnknown() }
                is MapUiEffect.ShowError -> launch { messages.failed(effect.error) }
                else -> camera.move(effect)
            }
        }
    }
    LaunchedEffect(links.request) {
        links.request?.let {
            viewModel.onEvent(MapUiEvent.SubjectClicked(it.subject))
            if (it.isSearch) viewModel.onEvent(MapUiEvent.SearchRequested(SearchRequest.Start(it.subject)))
            links.onRequestDone()
        }
    }
    MapScreen(
        state = state,
        camera = camera,
        actions =
            MapActions(
                viewModel::onEvent,
                askForLocation,
                links.onConnectionClick,
                links.onOpenAnimal,
                links.onNavigate,
                links.onAddSubject,
                links.onOutingClick,
                links.onNewOuting,
                onLayers = { isChoosingLayers = true },
                onOpenList = { scope.launch { sheet.bottomSheetState.expand() } },
            ),
        modifier = modifier,
        heading = { heading.value },
        sheet = sheet,
    )
    if (state.keepsScreenOn) KeepScreenOn()
    SearchQuestionSheet(state.question) { viewModel.onEvent(MapUiEvent.SearchRequested(it)) }
    if (isChoosingLayers) {
        LayersSheet(state.layers, viewModel::onEvent, links.onOpenPlaces, onClose = { isChoosingLayers = false })
    }
}

private fun MapCameraState.move(effect: MapUiEffect) {
    when (effect) {
        is MapUiEffect.CenterOn -> centerOn(effect.position)
        is MapUiEffect.KeepOn -> keepOn(effect.position)
        is MapUiEffect.Fit -> fit(effect.positions)
        is MapUiEffect.Expand -> expand(effect.positions)
        else -> Unit
    }
}

/** Asks the system for the permission, and helps if the user has to give it in the settings. */
@Composable
private fun rememberLocationRequest(
    messages: Messages,
    onAnswer: () -> Unit,
): () -> Unit {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val launcher =
        rememberLauncherForActivityResult(RequestMultiplePermissions()) { granted ->
            onAnswer()
            val canAskAgain = activity?.shouldShowRequestPermissionRationale(ACCESS_FINE_LOCATION) == true
            if (granted[ACCESS_FINE_LOCATION] != true && !canAskAgain) scope.launch { messages.locationIsDenied() }
        }
    return { launcher.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)) }
}
