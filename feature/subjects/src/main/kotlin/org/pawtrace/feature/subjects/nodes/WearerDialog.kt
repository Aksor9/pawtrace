package org.pawtrace.feature.subjects.nodes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.nodes.Candidate
import org.pawtrace.core.model.NodeNum
import org.pawtrace.feature.subjects.R
import org.pawtrace.feature.subjects.edit.DialogButton

/**
 * Who wears the node from now on. It asks to accept, because the positions that arrive meanwhile stay with
 * the animal that was chosen.
 */
@Composable
internal fun WearerDialog(
    state: NodeUiState,
    onEvent: (NodeUiEvent) -> Unit,
    onClose: () -> Unit,
) {
    val known = state.item?.known ?: return
    var chosen by remember { mutableStateOf(known.wearer?.id) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.node_who)) },
        text = {
            LazyColumn(Modifier.selectableGroup()) {
                items(state.candidates, key = { it.subject.id.value }) { candidate ->
                    val id = candidate.subject.id
                    CandidateRow(candidate, known.node.num, isChosen = id == chosen) { chosen = id }
                }
            }
        },
        confirmButton = {
            DialogButton(R.string.accept, isEnabled = chosen != null) {
                chosen?.let { onEvent(NodeUiEvent.Assigned(it)) }
                onClose()
            }
        },
        dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
    )
}

@Composable
private fun CandidateRow(
    candidate: Candidate,
    num: NodeNum,
    isChosen: Boolean,
    onClick: () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = TouchTarget.Critical)
        .selectable(isChosen, role = Role.RadioButton, onClick = onClick),
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterVertically,
) {
    RadioButton(isChosen, onClick = null)
    WearerAvatar(candidate.subject)
    Column {
        Text(candidate.subject.name)
        val other = candidate.current?.node?.takeIf { it.num != num }
        if (other != null) {
            Text(
                stringResource(R.string.node_replaces, other.displayName),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
