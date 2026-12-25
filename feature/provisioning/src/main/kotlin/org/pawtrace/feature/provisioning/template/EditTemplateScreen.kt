package org.pawtrace.feature.provisioning.template

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.help
import org.pawtrace.core.designsystem.format.title
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.feature.provisioning.R
import org.pawtrace.feature.provisioning.help
import org.pawtrace.feature.provisioning.title

@Composable
internal fun EditTemplateScreen(
    state: EditTemplateUiState,
    onEvent: (EditTemplateUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.imePadding()) {
    TitleBar(stringResource(R.string.template_title, stringResource(state.template.title)), onBack = onBack)
    state.error?.let { error ->
        Box(Modifier.padding(Spacing.Medium)) { Problem(error) { onEvent(EditTemplateUiEvent.ErrorDismissed) } }
    }
    if (state.settings == null) SkeletonList() else Fields(state, state.settings, onEvent)
}

@Composable
private fun Fields(
    state: EditTemplateUiState,
    settings: AppSettings,
    onEvent: (EditTemplateUiEvent) -> Unit,
) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.Medium),
    Arrangement.spacedBy(Spacing.Small),
) {
    Text(stringResource(R.string.template_help), Modifier.padding(horizontal = Spacing.Medium))
    // What the user writes in a number is only in its field, so going back to the usual values starts them again.
    var resets by remember { mutableStateOf(0) }
    key(resets) {
        state.template.fields.forEach { Field(it, state, settings, onEvent) }
    }
    if (state.isChanged) {
        Reset {
            onEvent(EditTemplateUiEvent.ResetConfirmed)
            resets++
        }
    }
}

/** A thing that the template can leave alone, with its value if it does not. */
@Composable
private fun Field(
    field: NodeField,
    state: EditTemplateUiState,
    settings: AppSettings,
    onEvent: (EditTemplateUiEvent) -> Unit,
) = Column {
    val isWritten = state.writes(field)
    SwitchRow(stringResource(field.title), isWritten, field.help?.let { stringResource(it) }) {
        onEvent(EditTemplateUiEvent.FieldSwitched(field, it))
    }
    if (!isWritten) return@Column
    Column(Modifier.padding(start = Spacing.Large, end = Spacing.Medium)) {
        FieldValue(field, state.template, settings, onEvent)
        if (field == NodeField.GPS_UPDATE && state.repeatsPositions) {
            Notice(stringResource(R.string.template_slow_gps))
        }
    }
}

@Composable
private fun Reset(onYes: () -> Unit) {
    var isAsking by remember { mutableStateOf(false) }
    TextButton(
        { isAsking = true },
        Modifier.padding(horizontal = Spacing.Small).heightIn(min = TouchTarget.Critical),
    ) { Text(stringResource(R.string.template_reset), style = MaterialTheme.typography.titleMedium) }
    if (isAsking) {
        QuestionDialog(
            R.string.template_reset_text,
            R.string.template_reset_yes,
            R.string.template_reset_no,
            onClose = { isAsking = false },
            onYes,
        )
    }
}
