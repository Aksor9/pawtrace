package org.pawtrace.feature.subjects.edit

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
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.model.NodeNum
import org.pawtrace.feature.subjects.R
import org.pawtrace.feature.subjects.nodes.roleText

/** Which collar the animal wears (RF-ANI-02). */
@Composable
internal fun TrackerField(
    form: EditSubjectUiState.Form,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = { Text(form.trackerText()) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(stringResource(R.string.tracker)) }

@Composable
private fun EditSubjectUiState.Form.trackerText(): String {
    val number = draft.tracker ?: return stringResource(R.string.tracker_none)
    // The app can forget a node while its form is open.
    val name = chosenTracker?.node?.displayName ?: NodeNum(number).userId
    val other = chosenTracker?.wearer?.takeIf { it.id != id }
    return if (other == null) name else stringResource(R.string.tracker_taken, name, other.name)
}

@Composable
internal fun TrackerChoice(
    form: EditSubjectUiState.Form,
    onEvent: (EditSubjectUiEvent) -> Unit,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.tracker)) },
    text = {
        val choose = { num: NodeNum? ->
            onEvent(EditSubjectUiEvent.TrackerChosen(num))
            onClose()
        }
        if (form.trackers.isEmpty()) {
            Text(stringResource(R.string.tracker_empty))
        } else {
            LazyColumn(Modifier.selectableGroup()) {
                item { TrackerRow(null, isChosen = form.draft.tracker == null) { choose(null) } }
                items(form.trackers, key = { it.node.num.value }) { known ->
                    val num = known.node.num
                    TrackerRow(known, isChosen = num.value == form.draft.tracker) { choose(num) }
                }
            }
        }
    },
    confirmButton = {},
    dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
)

/** @param known `null` for no collar. */
@Composable
private fun TrackerRow(
    known: KnownNode?,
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
    Column {
        Text(known?.node?.displayName ?: stringResource(R.string.tracker_none))
        known?.let { Text(roleText(it), style = MaterialTheme.typography.bodyMedium) }
    }
}
