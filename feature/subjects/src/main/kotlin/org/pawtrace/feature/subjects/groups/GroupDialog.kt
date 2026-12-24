package org.pawtrace.feature.subjects.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.feature.subjects.R
import org.pawtrace.feature.subjects.edit.DialogButton
import org.pawtrace.feature.subjects.nodes.WearerAvatar
import kotlin.uuid.Uuid

/** The name of a group and who is in it. */
@Composable
internal fun GroupDialog(
    group: SubjectGroup?,
    subjects: List<Subject>,
    onEvent: (GroupsUiEvent) -> Unit,
    onClose: () -> Unit,
) {
    var name by remember { mutableStateOf(group?.name.orEmpty()) }
    // With the archived ones, which are not in sight.
    var members by remember { mutableStateOf(group?.members.orEmpty()) }
    val tell = { event: GroupsUiEvent ->
        onEvent(event)
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (group == null) R.string.groups_new else R.string.groups_change)) },
        text = {
            LazyColumn {
                item { NameField(name) { name = it } }
                items(subjects, key = { it.id.value }) { subject ->
                    val id = subject.id
                    Member(subject, isIn = id in members) { isIn -> members = if (isIn) members + id else members - id }
                }
                if (group != null) item { DeleteGroup { tell(GroupsUiEvent.Deleted(group.id)) } }
            }
        },
        confirmButton = {
            DialogButton(R.string.subjects_save, isEnabled = name.isNotBlank()) {
                val id = group?.id ?: GroupId(Uuid.random().toString())
                tell(GroupsUiEvent.Saved(SubjectGroup(id, name.trim(), members)))
            }
        },
        dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
    )
}

@Composable
private fun NameField(
    name: String,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value = name,
    onValueChange = onChange,
    modifier = Modifier.fillMaxWidth(),
    label = { Text(stringResource(R.string.name)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
)

@Composable
private fun Member(
    subject: Subject,
    isIn: Boolean,
    onChange: (Boolean) -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = TouchTarget.Critical)
        .toggleable(isIn, role = Role.Checkbox, onValueChange = onChange),
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterVertically,
) {
    Checkbox(isIn, onCheckedChange = null)
    WearerAvatar(subject)
    Text(subject.name)
}

/** It needs no confirmation: its animals stay as they are. */
@Composable
private fun DeleteGroup(onClick: () -> Unit) =
    TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum)) {
        Text(stringResource(R.string.groups_delete), color = MaterialTheme.colorScheme.error)
    }
