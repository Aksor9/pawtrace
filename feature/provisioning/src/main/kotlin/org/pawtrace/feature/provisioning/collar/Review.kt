package org.pawtrace.feature.provisioning.collar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.theme.Spacing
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
        Changes(state.plan)
        if (isFirst) footer()
    }
    if (!isFirst) footer()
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
