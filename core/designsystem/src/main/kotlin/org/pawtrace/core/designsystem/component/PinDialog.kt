package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget

/** The PIN of the node with this [name], which another phone needs to connect to it (RF-PRV-08). */
@Composable
fun PinDialog(
    name: String,
    answer: PinAnswer,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.pin_title, name)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.Medium)) {
            if (answer is PinAnswer.Known) {
                Text(
                    answer.pin.reveal(),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.displaySmall,
                )
            }
            Text(stringResource(answer.help))
        }
    },
    confirmButton = {
        TextButton(onClose, Modifier.heightIn(min = TouchTarget.Minimum)) { Text(stringResource(R.string.pin_close)) }
    },
    properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
)

private val PinAnswer.help: Int
    get() =
        when (this) {
            is PinAnswer.Known -> R.string.pin_help
            is PinAnswer.Unknown -> R.string.pin_unknown
            is PinAnswer.NoLock -> R.string.pin_no_lock
        }
