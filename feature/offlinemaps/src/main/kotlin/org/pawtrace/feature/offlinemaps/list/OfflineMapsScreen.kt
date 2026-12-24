package org.pawtrace.feature.offlinemaps.list

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.format.sizeText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.map.MapImport
import org.pawtrace.feature.offlinemaps.R
import org.pawtrace.core.designsystem.R as DesignR

/** @param onDownload opens the choice of a new map. */
@Composable
fun OfflineMapsRoute(
    onDownload: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OfflineMapsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<MapDialog?>(null) }
    val pickFile = rememberMapPicker { viewModel.onEvent(OfflineMapsUiEvent.FilePicked(it)) }
    val actions = OfflineMapsActions(viewModel::onEvent, { dialog = it }, onDownload, pickFile, onBack)
    OfflineMapsScreen(state, actions, modifier)
    dialog?.let { MapDialog(it, viewModel::onEvent) { dialog = null } }
}

internal class OfflineMapsActions(
    val onEvent: (OfflineMapsUiEvent) -> Unit,
    val openDialog: (MapDialog) -> Unit = {},
    val onDownload: () -> Unit = {},
    val onPickFile: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/** The app sees only the file that the user chooses, so it needs no permission. */
@Composable
private fun rememberMapPicker(onPicked: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) onPicked(it.toString()) }
    return {
        try {
            // Android does not know this kind of file, so it can not leave out the rest.
            launcher.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            // This phone has nothing to choose files with. It is told as a file that is not there.
            onPicked("")
        }
    }
}

@Composable
internal fun OfflineMapsScreen(
    state: OfflineMapsUiState,
    actions: OfflineMapsActions,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.maps_title), onBack = actions.onBack)
    Box(Modifier.weight(1f)) {
        when {
            state.maps == null -> SkeletonList()
            state.maps.isEmpty() -> NoMaps(state, actions.onEvent)
            else -> Maps(state.maps, state, actions)
        }
    }
    if (state.maps != null) {
        Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
            ActionButtonLarge(
                stringResource(R.string.maps_download),
                actions.onDownload,
                Modifier.fillMaxWidth(),
                icon = painterResource(DesignR.drawable.ic_download),
            )
            OutlinedButton(
                actions.onPickFile,
                Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical),
                enabled = state.import !is MapImport.Running,
            ) { Text(stringResource(R.string.maps_import)) }
        }
    }
}

@Composable
private fun NoMaps(
    state: OfflineMapsUiState,
    onEvent: (OfflineMapsUiEvent) -> Unit,
) = Column(Modifier.verticalScroll(rememberScrollState())) {
    Column(Modifier.padding(horizontal = Spacing.Medium)) { News(state, onEvent) }
    EmptyState(
        stringResource(R.string.maps_none),
        stringResource(R.string.maps_none_text),
        icon = painterResource(DesignR.drawable.ic_map),
    )
}

@Composable
private fun Maps(
    maps: List<ShownMap>,
    state: OfflineMapsUiState,
    actions: OfflineMapsActions,
) = LazyColumn(
    Modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = Spacing.Medium),
    verticalArrangement = Arrangement.spacedBy(Spacing.Small),
) {
    item { News(state, actions.onEvent) }
    items(maps, key = { it.region.id.value }) { MapCard(it, actions) }
    state.storage?.let { item { Storage(it) } }
}

/** What happened while the user was looking at something else. */
@Composable
private fun News(
    state: OfflineMapsUiState,
    onEvent: (OfflineMapsUiEvent) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val close = stringResource(DesignR.string.action_dismiss)
    state.error?.let {
        Warning(stringResource(it.message), close) { onEvent(OfflineMapsUiEvent.ErrorCleared) }
    }
    when (val import = state.import) {
        is MapImport.None -> {}

        is MapImport.Running -> {
            ImportCard(import.progress?.fraction) { onEvent(OfflineMapsUiEvent.ImportCleared) }
        }

        is MapImport.Failed -> {
            Warning(stringResource(import.error.message), close) { onEvent(OfflineMapsUiEvent.ImportCleared) }
        }
    }
}

@Composable
private fun Storage(storage: MapStorage) =
    Column(Modifier.padding(vertical = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        Text(stringResource(R.string.maps_storage, sizeText(storage.used), sizeText(storage.quota)))
        LinearProgressIndicator(
            progress = { (storage.used.toFloat() / storage.quota).coerceIn(0f, 1f) },
            Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.maps_storage_free, sizeText(storage.freeInPhone)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
