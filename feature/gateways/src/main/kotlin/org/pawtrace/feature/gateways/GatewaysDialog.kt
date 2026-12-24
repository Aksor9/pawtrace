package org.pawtrace.feature.gateways

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.model.GatewayId

/** What is open above the screen. */
internal sealed interface GatewaysDialog {
    /** A node in the local network (RF-CON-03). */
    data object Address : GatewaysDialog

    data class Forget(
        val id: GatewayId,
        val name: String,
    ) : GatewaysDialog
}

@Composable
internal fun GatewaysDialog(
    dialog: GatewaysDialog,
    usualPort: Int,
    onEvent: (GatewaysUiEvent) -> Unit,
    onClose: () -> Unit,
) = when (dialog) {
    GatewaysDialog.Address -> AddressDialog(usualPort, onEvent, onClose)
    is GatewaysDialog.Forget -> ForgetDialog(dialog, onEvent, onClose)
}

@Composable
private fun ForgetDialog(
    dialog: GatewaysDialog.Forget,
    onEvent: (GatewaysUiEvent) -> Unit,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.forget_title, dialog.name)) },
    text = { Text(stringResource(R.string.forget_text)) },
    confirmButton = {
        DialogButton(R.string.forget) {
            onEvent(GatewaysUiEvent.ForgetConfirmed(dialog.id))
            onClose()
        }
    },
    dismissButton = { DialogButton(R.string.cancel, onClick = onClose) },
)

@Composable
private fun AddressDialog(
    usualPort: Int,
    onEvent: (GatewaysUiEvent) -> Unit,
    onClose: () -> Unit,
) {
    var host by rememberSaveable { mutableStateOf("") }
    var portText by rememberSaveable { mutableStateOf(usualPort.toString()) }
    val port = portText.toIntOrNull()?.takeIf { it in PORTS }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.add_address)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.Medium)) {
                Text(stringResource(R.string.address_text))
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.trim() },
                    label = { Text(stringResource(R.string.host)) },
                    placeholder = { Text(stringResource(R.string.host_example)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.trim() },
                    label = { Text(stringResource(R.string.port)) },
                    supportingText = { if (port == null) Text(stringResource(R.string.port_error)) },
                    isError = port == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            DialogButton(R.string.connect, isEnabled = host.isNotEmpty() && port != null) {
                if (port != null) onEvent(GatewaysUiEvent.AddressEntered(host, port))
                onClose()
            }
        },
        dismissButton = { DialogButton(R.string.cancel, onClick = onClose) },
    )
}

@Composable
private fun DialogButton(
    @StringRes text: Int,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum), enabled = isEnabled) {
    Text(stringResource(text))
}

private val PORTS = 1..65_535
