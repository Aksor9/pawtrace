package org.pawtrace.feature.settings.protocol

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.Done
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.fileName
import org.pawtrace.core.designsystem.phone.rememberFileChooser
import org.pawtrace.core.designsystem.phone.rememberFilePicker
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.feature.settings.R

@Composable
fun ProtocolRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProtocolViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val save = rememberFileChooser(JSON) { viewModel.onEvent(ProtocolUiEvent.FileChosen(it)) }
    val open = rememberFilePicker { viewModel.onEvent(ProtocolUiEvent.FilePicked(it)) }
    val files = ProtocolFiles({ save(fileName(NAME, viewModel.now, "json")) }, open)
    ProtocolScreen(state, viewModel::onEvent, files, onBack, modifier)
}

/** What the screen asks the phone. */
internal class ProtocolFiles(
    val onSave: () -> Unit = {},
    val onOpen: () -> Unit = {},
)

@Composable
internal fun ProtocolScreen(
    state: ProtocolUiState,
    onEvent: (ProtocolUiEvent) -> Unit,
    files: ProtocolFiles,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.protocol_title), onBack = onBack)
    when (state) {
        is ProtocolUiState.Loading -> SkeletonList()
        is ProtocolUiState.Content -> Content(state, onEvent, files)
    }
}

@Composable
private fun Content(
    state: ProtocolUiState.Content,
    onEvent: (ProtocolUiEvent) -> Unit,
    files: ProtocolFiles,
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val fields = remember(state.profile) { state.fields }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
            Text(stringResource(R.string.protocol_help))
            if (state.isForNextStart) Notice(stringResource(R.string.protocol_next_start))
            when (val progress = state.progress) {
                is ProtocolProgress.None -> Unit
                is ProtocolProgress.Saved -> Done(stringResource(R.string.protocol_saved))
                is ProtocolProgress.Failed -> Problem(progress.error) { onEvent(progress.request) }
            }
            Button(R.string.protocol_save_file, files.onSave)
            Button(R.string.protocol_open_file, files.onOpen)
            if (fields.any { it.isChanged }) Reset { onEvent(ProtocolUiEvent.ResetConfirmed) }
        }
        fields.forEach { field -> Item(field) { editing = field.name } }
    }
    fields.find { it.name == editing }?.let { field ->
        FieldEditor(field, state.profile, onClose = { editing = null }) { text ->
            editing = null
            onEvent(ProtocolUiEvent.Changed(field.name, text))
        }
    }
}

@Composable
private fun Item(
    field: ProfileField,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = {
        Column {
            Text(field.text, maxLines = MAX_LINES, overflow = TextOverflow.Ellipsis)
            if (field.isChanged) {
                Text(
                    stringResource(R.string.settings_changed, field.default),
                    maxLines = MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(field.title) }

/** The name of the document if a new version of the app forgets to say what it is. */
internal val ProfileField.title: String
    @Composable get() = FieldTitles[name]?.let { stringResource(it) } ?: name

@Composable
private fun Reset(onYes: () -> Unit) {
    var isAsking by remember { mutableStateOf(false) }
    Button(R.string.protocol_reset) { isAsking = true }
    if (isAsking) {
        QuestionDialog(
            R.string.protocol_reset_text,
            R.string.protocol_reset,
            R.string.settings_close,
            onClose = { isAsking = false },
            onYes,
        )
    }
}

@Composable
private fun Button(
    text: Int,
    onClick: () -> Unit,
) = OutlinedButton(onClick, Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical)) {
    Text(stringResource(text))
}

/** The list of regions is as long as the rest. */
private const val MAX_LINES = 2
private const val JSON = "application/json"
private const val NAME = "pawtrace protocol"
