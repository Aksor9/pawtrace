package org.pawtrace.feature.settings.protocol

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.protocol.withField
import org.pawtrace.feature.settings.R

/** Changes one value of the [profile]. What is not valid with the rest cannot be saved. */
@Composable
internal fun FieldEditor(
    field: ProfileField,
    profile: ProtocolProfile,
    onClose: () -> Unit,
    onSave: (String) -> Unit,
) {
    var written by rememberSaveable { mutableStateOf(field.text) }
    val isWrong = profile.withField(field.name, written) is AppResult.Err
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(field.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.Small)) {
                OutlinedTextField(
                    written,
                    { written = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(field.name) },
                    supportingText = if (isWrong) ({ Text(stringResource(R.string.protocol_wrong)) }) else null,
                    isError = isWrong,
                    maxLines = MAX_EDITED_LINES,
                )
                if (field.isChanged) {
                    TextButton({ onSave(field.default) }, Modifier.heightIn(min = TouchTarget.Minimum)) {
                        Text(stringResource(R.string.settings_use_default, field.default))
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(written) }, Modifier.heightIn(min = TouchTarget.Minimum), enabled = !isWrong) {
                Text(stringResource(R.string.settings_save))
            }
        },
        dismissButton = {
            TextButton(onClose, Modifier.heightIn(min = TouchTarget.Minimum)) {
                Text(stringResource(R.string.settings_close))
            }
        },
    )
}

private const val MAX_EDITED_LINES = 6
