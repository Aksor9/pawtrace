package org.pawtrace.feature.subjects.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.subject.DraftProblem
import org.pawtrace.feature.subjects.R
import org.pawtrace.feature.subjects.edit.EditSubjectUiState.Form
import org.pawtrace.feature.subjects.nodes.NewKeyWarning

@Composable
internal fun EditSubjectScreen(
    state: EditSubjectUiState,
    actions: EditSubjectActions,
    modifier: Modifier = Modifier,
) = Column(modifier.imePadding()) {
    val isNew = (state as? Form)?.isNew == true
    TitleBar(stringResource(if (isNew) R.string.new_title else R.string.edit_title), onBack = actions.onBack)
    when (state) {
        is EditSubjectUiState.Loading -> SkeletonList()
        is Form -> Form(state, actions)
    }
}

@Composable
private fun Form(
    form: Form,
    actions: EditSubjectActions,
) = Column {
    Column(
        Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(vertical = Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
    ) {
        val onEvent = actions.onEvent
        if (form.isArchived) Archived { onEvent(EditSubjectUiEvent.RestoreClicked) }
        Picture(form, actions)
        DraftField(
            R.string.name,
            form.draft.name,
            KeyboardCapitalization.Words,
            problem = R.string.name_missing.takeIf { DraftProblem.NO_NAME in form.problems },
        ) { onEvent(EditSubjectUiEvent.NameChanged(it)) }
        SpeciesField(form) { actions.openDialog(EditSubjectDialog.ChooseSpecies) }
        if (!form.isArchived) TrackerField(form) { actions.openDialog(EditSubjectDialog.ChooseTracker) }
        form.suspectTracker?.let { known ->
            Box(Modifier.padding(horizontal = Spacing.Medium)) {
                NewKeyWarning(known) { onEvent(EditSubjectUiEvent.KeyTrusted) }
            }
        }
        ColorSection(form, actions)
        IconSection(form) { onEvent(EditSubjectUiEvent.IconChosen(it)) }
        DraftField(
            R.string.identification,
            form.draft.identification,
            KeyboardCapitalization.Characters,
            help = R.string.identification_help,
        ) { onEvent(EditSubjectUiEvent.IdentificationChanged(it)) }
        DraftField(R.string.notes, form.draft.notes, isLong = true) { onEvent(EditSubjectUiEvent.NotesChanged(it)) }
        SettingsSection(form) { actions.openDialog(EditSubjectDialog.ChangeSetting(it)) }
        if (!form.isNew) Farewell(form, actions.openDialog)
    }
    // Next to the button that causes it, wherever the form is scrolled to.
    form.error?.let { error ->
        Box(Modifier.padding(horizontal = Spacing.Medium)) {
            Problem(error) { actions.onEvent(EditSubjectUiEvent.Retried) }
        }
    }
    ActionButtonLarge(
        stringResource(R.string.subjects_save),
        { actions.onEvent(EditSubjectUiEvent.SaveClicked) },
        Modifier.fillMaxWidth().padding(Spacing.Medium),
    )
}

@Composable
private fun Picture(
    form: Form,
    actions: EditSubjectActions,
) = Row(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterVertically,
) {
    val draft = form.draft
    val hasNoInitial = draft.name.isBlank() && draft.iconKey == SubjectIcons.INITIAL
    SubjectAvatar(
        draft.name,
        Color(draft.color),
        icon = SubjectIcons.painter(if (hasNoInitial) SubjectIcons.PAW else draft.iconKey),
        photoUri = draft.photoUri,
        size = 96.dp,
    )
    FlowRow {
        FormButton(if (draft.photoUri == null) R.string.photo_choose else R.string.photo_change, actions.onPickPhoto)
        if (draft.photoUri != null) {
            FormButton(R.string.photo_remove) { actions.onEvent(EditSubjectUiEvent.PhotoRemoved) }
        }
    }
}

@Composable
private fun SpeciesField(
    form: Form,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = {
        val species = form.chosenSpecies
        if (species == null && DraftProblem.NO_SPECIES in form.problems) {
            Text(stringResource(R.string.species_missing), color = MaterialTheme.colorScheme.error)
        } else {
            Text(species?.name ?: stringResource(R.string.species_choose))
        }
    },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(stringResource(R.string.species)) }

/** Why it is not on the map, and the way back (RF-ANI-05). */
@Composable
private fun Archived(onRestore: () -> Unit) =
    Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        Text(stringResource(R.string.archived_note))
        OutlinedButton(onRestore, Modifier.heightIn(min = TouchTarget.Critical)) {
            Text(stringResource(R.string.restore))
        }
    }

@Composable
private fun Farewell(
    form: Form,
    openDialog: (EditSubjectDialog) -> Unit,
) = Column(Modifier.padding(horizontal = Spacing.Small)) {
    if (!form.isArchived) FormButton(R.string.archive) { openDialog(EditSubjectDialog.Archive) }
    TextButton({ openDialog(EditSubjectDialog.Delete) }, Modifier.heightIn(min = TouchTarget.Critical)) {
        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun SectionTitle(
    @StringRes text: Int,
) = Text(
    stringResource(text),
    Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)

@Composable
internal fun FormButton(
    @StringRes text: Int,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Critical)) { Text(stringResource(text)) }

/**
 * A text of the draft. The field keeps what is being written, so that a slow phone never loses a letter,
 * and tells it at once.
 */
@Composable
private fun DraftField(
    @StringRes label: Int,
    text: String,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    @StringRes help: Int? = null,
    @StringRes problem: Int? = null,
    isLong: Boolean = false,
    onChange: (String) -> Unit,
) {
    val field = rememberTextFieldState(text)
    val report by rememberUpdatedState(onChange)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.drop(1).collect { report(it) } }
    val support = problem ?: help
    OutlinedTextField(
        field,
        Modifier.fillMaxWidth().padding(horizontal = Spacing.Medium),
        label = { Text(stringResource(label)) },
        supportingText = support?.let { { Text(stringResource(it)) } },
        isError = problem != null,
        keyboardOptions = KeyboardOptions(capitalization),
        lineLimits = if (isLong) TextFieldLineLimits.Default else TextFieldLineLimits.SingleLine,
    )
}
