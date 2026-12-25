package org.pawtrace.feature.provisioning.collar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.format.shortDayText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.feature.provisioning.Block
import org.pawtrace.feature.provisioning.Changes
import org.pawtrace.feature.provisioning.Failure
import org.pawtrace.feature.provisioning.R

/** RF-PRV-02: what the app is going to write in the collar, with the name that the user wants. */
@Composable
internal fun Review(
    state: CollarSetupUiState.Review,
    onEvent: (CollarSetupUiEvent) -> Unit,
) = Column(Modifier.imePadding()) {
    // The first time, whoever gets to the button has gone through what it writes.
    val isFirst = state.error == null
    val footer = @Composable { Write(state) { onEvent(CollarSetupUiEvent.WriteClicked) } }
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = Spacing.Medium),
    ) {
        Block {
            Text(
                state.model ?: stringResource(R.string.setup_unknown_model),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Name(state) { onEvent(CollarSetupUiEvent.NameChanged(it)) }
        }
        if (state.copies.isNotEmpty()) Copies(state) { onEvent(CollarSetupUiEvent.CopyChosen(it)) }
        Changes(state.plan)
        if (isFirst) footer()
    }
    if (!isFirst) footer()
}

/** RF-PRV-06: a collar that somebody reset can be as it was, and a new one as one that broke. */
@Composable
private fun Copies(
    state: CollarSetupUiState.Review,
    onChoose: (CollarCopy?) -> Unit,
) = Column(Modifier.padding(bottom = Spacing.Medium)) {
    SectionTitle(R.string.collar_copies)
    if (state.isLost) {
        Text(
            stringResource(R.string.collar_copy_lost),
            Modifier.padding(horizontal = Spacing.Medium).padding(bottom = Spacing.Small),
        )
    }
    val context = LocalContext.current
    Column(Modifier.selectableGroup()) {
        state.copies.forEach { copy ->
            ChoiceRow(
                stringResource(R.string.collar_copy_as, copy.name ?: copy.node.userId),
                isChosen = copy == state.copy,
                help = stringResource(R.string.collar_copy_date, context.shortDayText(copy.savedAt)),
            ) { onChoose(copy) }
        }
        ChoiceRow(
            stringResource(R.string.collar_copy_none),
            isChosen = state.copy == null,
            help = stringResource(R.string.collar_copy_none_help),
        ) { onChoose(null) }
    }
}

@Composable
private fun Write(
    state: CollarSetupUiState.Review,
    onClick: () -> Unit,
) = Column(Modifier.fillMaxWidth().padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    val changes = state.plan.changes.size
    if (state.error == null) {
        Text(
            stringResource(R.string.collar_restart_note),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    } else {
        Failure(R.string.setup_failed, state.error)
    }
    ActionButtonLarge(
        if (state.error == null && changes > 0) {
            pluralStringResource(R.plurals.setup_write, changes, changes)
        } else {
            stringResource(R.string.setup_write_again)
        },
        onClick,
        Modifier.fillMaxWidth(),
        enabled = state.isNameValid,
    )
}

@Composable
private fun Name(
    state: CollarSetupUiState.Review,
    onChange: (String) -> Unit,
) {
    val isTooLong = !state.isNameValid && state.name.isNotBlank()
    OutlinedTextField(
        state.name,
        onChange,
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.collar_name)) },
        supportingText = {
            Text(stringResource(if (isTooLong) R.string.collar_name_too_long else R.string.collar_name_help))
        },
        isError = isTooLong,
        singleLine = true,
    )
}
