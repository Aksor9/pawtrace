package org.pawtrace.feature.provisioning.access

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.PublicKey
import org.pawtrace.feature.provisioning.R

/** Two nodes can have the same name, so each one goes with its number. */
@Composable
internal fun AddDialog(
    candidates: List<Node>,
    onClose: () -> Unit,
    onAdd: (PublicKey) -> Unit,
) {
    var chosen by remember { mutableStateOf<PublicKey?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.access_add)) },
        text = {
            Column {
                Text(stringResource(R.string.access_add_text))
                LazyColumn(Modifier.selectableGroup()) {
                    items(candidates, key = { it.num.value }) { node ->
                        ChoiceRow(node.displayName, isChosen = node.publicKey == chosen, node.num.userId) {
                            chosen = node.publicKey
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                {
                    chosen?.let(onAdd)
                    onClose()
                },
                Modifier.heightIn(min = TouchTarget.Minimum),
                enabled = chosen != null,
            ) { Text(stringResource(R.string.access_add_yes)) }
        },
        dismissButton = {
            TextButton(onClose, Modifier.heightIn(min = TouchTarget.Minimum)) {
                Text(stringResource(R.string.access_cancel))
            }
        },
    )
}
