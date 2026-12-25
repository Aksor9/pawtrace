package org.pawtrace.feature.outings.card

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Done
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.fileName
import org.pawtrace.core.designsystem.phone.rememberFileChooser
import org.pawtrace.core.designsystem.phone.sendFile
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.mapui.camera.rememberMapCameraState
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.outings.R

@Composable
fun CardRoute(
    outing: OutingId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CardViewModel = hiltViewModel<CardViewModel, CardViewModel.Factory> { it.create(outing.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onBack)
    val choose by rememberUpdatedState(
        rememberFileChooser(IMAGE_TYPE) { viewModel.onEvent(CardUiEvent.FileChosen(it)) },
    )
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is CardUiEffect.Close -> close()
                is CardUiEffect.AskForFile -> choose(fileName(effect.name, effect.at, IMAGE_EXTENSION))
            }
        }
    }
    val context = LocalContext.current
    CardScreen(state, viewModel::onEvent, onSend = { context.sendFile(it, IMAGE_TYPE) }, onBack, modifier)
}

@Composable
internal fun CardScreen(
    state: CardUiState,
    onEvent: (CardUiEvent) -> Unit,
    onSend: (address: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.summary_share), onBack = onBack)
    when (state) {
        is CardUiState.Loading -> SkeletonList()
        is CardUiState.Content -> Content(state, onEvent, onSend)
    }
}

@Composable
private fun Content(
    state: CardUiState.Content,
    onEvent: (CardUiEvent) -> Unit,
    onSend: (address: String) -> Unit,
) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(vertical = Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterHorizontally,
) {
    val map = rememberMapCameraState()
    val camera = rememberCardCamera(map)
    val scope = rememberCoroutineScope()
    val inset = Modifier.padding(horizontal = Spacing.Medium)
    OutingCard(
        state,
        map,
        camera.still,
        inset.widthIn(max = WIDEST).border(1.dp, MaterialTheme.colorScheme.outlineVariant).then(camera.aim),
    )
    SwitchRow(
        stringResource(R.string.card_place),
        state.showsPlace,
        stringResource(if (state.showsPlace) R.string.card_place_shown else R.string.card_place_hidden),
        isEnabled = !camera.isBusy,
    ) { onEvent(CardUiEvent.PlaceChanged(it)) }
    Column(inset.fillMaxWidth(), Arrangement.spacedBy(Spacing.Medium)) {
        val save = {
            scope.launch { onEvent(CardUiEvent.PictureTaken(camera.take(hasMap = state.showsPlace))) }
            Unit
        }
        val isBusy = camera.isBusy || state.progress is CardProgress.Saving
        ActionButtonLarge(stringResource(R.string.card_save), save, Modifier.fillMaxWidth(), enabled = !isBusy)
        when (val progress = state.progress) {
            is CardProgress.None, is CardProgress.Saving -> {}

            is CardProgress.Saved -> {
                Done(stringResource(R.string.card_saved))
                val send = { onSend(progress.address) }
                SecondaryActionLarge(stringResource(R.string.card_send), send, Modifier.fillMaxWidth())
            }

            is CardProgress.Interrupted -> {
                Notice(stringResource(R.string.card_interrupted))
            }

            is CardProgress.Failed -> {
                Problem(progress.error) { save() }
            }
        }
    }
}

private const val IMAGE_TYPE = "image/png"
private const val IMAGE_EXTENSION = "png"

/** A larger one would only have more space around the letters. */
private val WIDEST = 480.dp
