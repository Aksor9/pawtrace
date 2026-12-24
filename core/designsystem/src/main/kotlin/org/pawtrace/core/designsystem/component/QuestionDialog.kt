package org.pawtrace.core.designsystem.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.theme.TouchTarget

/**
 * Asks before something that the user could regret. The answers say what they do, instead of "Yes" and "No".
 *
 * @param onClose always comes before [onYes].
 */
@Composable
fun QuestionDialog(
    @StringRes text: Int,
    @StringRes yes: Int,
    @StringRes no: Int,
    onClose: () -> Unit,
    onYes: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    text = { Text(stringResource(text)) },
    confirmButton = {
        DialogButton(yes) {
            onClose()
            onYes()
        }
    },
    dismissButton = { DialogButton(no, onClose) },
)

@Composable
private fun DialogButton(
    @StringRes text: Int,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum)) { Text(stringResource(text)) }
