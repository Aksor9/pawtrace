package org.pawtrace.feature.share.export

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.format.fileName
import org.pawtrace.core.designsystem.phone.rememberFileChooser
import org.pawtrace.core.domain.export.TrackFormat
import org.pawtrace.core.model.OutingId
import kotlin.time.Instant

/**
 * @param outing `null` to choose an animal, and then everything that is stored about it goes to the file.
 * @param part of the outing, or `null` for all of it.
 */
@Composable
fun ExportTracksRoute(
    outing: OutingId?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    part: ClosedRange<Instant>? = null,
    viewModel: ExportTracksViewModel =
        hiltViewModel<ExportTracksViewModel, ExportTracksViewModel.Factory> { it.create(outing?.value, part) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val onChosen = { address: String -> viewModel.onEvent(ExportTracksUiEvent.FileChosen(address)) }
    // Android wants to know the kind of file before it is chosen.
    val choosers by rememberUpdatedState(
        TrackFormat.entries.associateWith { rememberFileChooser(it.mimeType, onChosen) },
    )
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ExportTracksUiEffect.AskForFile -> {
                    choosers.getValue(effect.format)(fileName(effect.name, effect.at, effect.format.extension))
                }
            }
        }
    }
    ExportTracksScreen(state, viewModel::onEvent, onBack, modifier)
}
