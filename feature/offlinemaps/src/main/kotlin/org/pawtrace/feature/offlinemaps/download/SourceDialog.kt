package org.pawtrace.feature.offlinemaps.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.feature.offlinemaps.ChoiceDialog
import org.pawtrace.feature.offlinemaps.R

/** What is open about a source. */
internal sealed interface SourceDialog {
    data class WriteKey(
        val id: MapSourceId,
        val name: String,
    ) : SourceDialog

    data class Remove(
        val id: MapSourceId,
        val name: String,
    ) : SourceDialog
}

@Composable
internal fun SourceDialog(
    dialog: SourceDialog,
    onEvent: (DownloadMapUiEvent) -> Unit,
    onClose: () -> Unit,
) = when (dialog) {
    is SourceDialog.WriteKey -> {
        KeyDialog(dialog.name, { onEvent(DownloadMapUiEvent.KeyWritten(dialog.id, Secret(it))) }, onClose)
    }

    is SourceDialog.Remove -> {
        ChoiceDialog(
            title = stringResource(R.string.download_source_remove_title, dialog.name),
            confirm = R.string.download_source_remove,
            onConfirm = { onEvent(DownloadMapUiEvent.SourceRemoved(dialog.id)) },
            onClose = onClose,
        ) { Text(stringResource(R.string.download_source_remove_text)) }
    }
}

@Composable
private fun KeyDialog(
    name: String,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
) {
    // It is not saveable, because that would write it to the disk without encryption.
    var key by remember { mutableStateOf("") }
    ChoiceDialog(
        title = stringResource(R.string.download_key_title, name),
        confirm = R.string.maps_save,
        onConfirm = { onSave(key.trim()) },
        onClose = onClose,
        isReady = key.isNotBlank(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
            Text(stringResource(R.string.download_key_text))
            OutlinedTextField(
                key,
                { key = it },
                label = { Text(stringResource(R.string.download_key)) },
                singleLine = true,
                // The keyboard neither corrects it nor learns it.
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
            )
        }
    }
}
