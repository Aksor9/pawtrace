package org.pawtrace.feature.subjects.edit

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
import androidx.compose.ui.text.input.KeyboardType
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.subject.SubjectSetting
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.feature.subjects.R

/** What is open above the form. */
internal sealed interface EditSubjectDialog {
    data object ChooseSpecies : EditSubjectDialog

    data object ChooseTracker : EditSubjectDialog

    data object ChooseColor : EditSubjectDialog

    data class ChangeSetting(
        val setting: SubjectSetting,
    ) : EditSubjectDialog

    data object Archive : EditSubjectDialog

    data object Delete : EditSubjectDialog

    data object Discard : EditSubjectDialog
}

internal class DialogActions(
    val onEvent: (EditSubjectUiEvent) -> Unit,
    /** Leaves the form without saving. */
    val onDiscard: () -> Unit,
    val onEditSpecies: () -> Unit,
)

@Composable
internal fun EditSubjectDialog(
    dialog: EditSubjectDialog,
    form: EditSubjectUiState.Form,
    actions: DialogActions,
    onClose: () -> Unit,
) = when (dialog) {
    EditSubjectDialog.ChooseSpecies -> {
        SpeciesChoice(form, actions, onClose)
    }

    EditSubjectDialog.ChooseTracker -> {
        TrackerChoice(form, actions.onEvent, onClose)
    }

    EditSubjectDialog.ChooseColor -> {
        ColorChoice(ColorArgb(form.draft.color), actions.onEvent, onClose)
    }

    is EditSubjectDialog.ChangeSetting -> {
        SettingDialog(dialog.setting, form, actions.onEvent, onClose)
    }

    EditSubjectDialog.Archive -> {
        val title = stringResource(R.string.archive_title, form.draft.name)
        val confirm = { actions.onEvent(EditSubjectUiEvent.ArchiveConfirmed) }
        FarewellDialog(title, R.string.archive_text, R.string.archive, confirm, onClose)
    }

    EditSubjectDialog.Delete -> {
        val title = stringResource(R.string.delete_title, form.draft.name)
        val confirm = { actions.onEvent(EditSubjectUiEvent.DeleteConfirmed) }
        FarewellDialog(title, R.string.delete_text, R.string.delete, confirm, onClose)
    }

    EditSubjectDialog.Discard -> {
        DiscardDialog(actions.onDiscard, onClose)
    }
}

/** For what takes the animal out of sight. */
@Composable
private fun FarewellDialog(
    title: String,
    @StringRes text: Int,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = { Text(stringResource(text)) },
    confirmButton = {
        DialogButton(confirm) {
            onConfirm()
            onClose()
        }
    },
    dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
)

@Composable
private fun DiscardDialog(
    onDiscard: () -> Unit,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.discard_title)) },
    text = { Text(stringResource(R.string.discard_text)) },
    confirmButton = {
        DialogButton(R.string.discard) {
            onClose()
            onDiscard()
        }
    },
    dismissButton = { DialogButton(R.string.keep_editing, onClick = onClose) },
)

/** A number for this animal alone, or the global one again. */
@Composable
private fun SettingDialog(
    own: SubjectSetting,
    form: EditSubjectUiState.Form,
    onEvent: (EditSubjectUiEvent) -> Unit,
    onClose: () -> Unit,
) {
    val units = form.global[Defaults.UI_UNITS]
    val input = SettingInput(own, units)
    val change = { value: Int? ->
        onEvent(EditSubjectUiEvent.SettingChanged(own, value))
        onClose()
    }
    var text by rememberSaveable { mutableStateOf(input.write(form.settings[own].value)) }
    val value = input.read(text)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(own.label)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.Medium)) {
                Text(stringResource(own.help))
                NumberField(text, stringResource(input.unit), input.range, isWrong = value == null) { text = it }
                GlobalValueButton(own, form, units) { change(null) }
            }
        },
        confirmButton = { DialogButton(R.string.accept, isEnabled = value != null) { change(value) } },
        dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
    )
}

@Composable
private fun GlobalValueButton(
    own: SubjectSetting,
    form: EditSubjectUiState.Form,
    units: Units,
    onClick: () -> Unit,
) {
    if (own !in form.draft.ownSettings) return
    TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum)) {
        Text(stringResource(R.string.use_global, own.format(form.global[own.setting], units)))
    }
}

/** A number in a [range], which is always in sight. */
@Composable
internal fun NumberField(
    text: String,
    label: String,
    range: IntRange,
    isWrong: Boolean,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value = text,
    onValueChange = { onChange(it.trim()) },
    label = { Text(label) },
    supportingText = { Text(stringResource(R.string.range, range.first, range.last)) },
    isError = isWrong,
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
)

@Composable
internal fun DialogButton(
    @StringRes text: Int,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum), enabled = isEnabled) {
    Text(stringResource(text))
}
