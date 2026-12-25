package org.pawtrace.feature.settings.usage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.Done
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.core.domain.settings.UsageProfiles
import org.pawtrace.feature.settings.R
import org.pawtrace.feature.settings.entry.valueText

/**
 * @param onBack `null` if there is nothing behind.
 * @param onContinue for the first time that the app opens: what comes next, with a profile or without it.
 */
@Composable
fun UsageRoute(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onContinue: (() -> Unit)? = null,
    viewModel: UsageViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    UsageScreen(state, viewModel::onEvent, modifier, onBack, onContinue)
}

@Composable
internal fun UsageScreen(
    state: UsageUiState,
    onEvent: (UsageUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onContinue: (() -> Unit)? = null,
) = Column(modifier) {
    TitleBar(stringResource(R.string.usage_title), onBack = onBack)
    when (state) {
        is UsageUiState.Loading -> {
            SkeletonList()
        }

        is UsageUiState.Content -> {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Content(state, onEvent) }
            Column(
                Modifier.fillMaxWidth().padding(Spacing.Medium),
                Arrangement.spacedBy(Spacing.Small),
                Alignment.CenterHorizontally,
            ) { Buttons(state, onEvent, onContinue) }
        }
    }
}

@Composable
private fun Content(
    state: UsageUiState.Content,
    onEvent: (UsageUiEvent) -> Unit,
) {
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
        Text(stringResource(R.string.usage_text))
        if (state.current != UsageProfile.CUSTOM) {
            Done(stringResource(R.string.usage_applied, stringResource(state.current.label)))
        }
        if (state.canUndo) {
            SecondaryActionLarge(
                stringResource(R.string.usage_undo),
                { onEvent(UsageUiEvent.Undone) },
                Modifier.fillMaxWidth(),
            )
        }
    }
    UsageProfiles.profiles.forEach { profile ->
        ChoiceRow(
            stringResource(profile.label),
            isChosen = profile == (state.preview?.profile ?: state.current),
            profile.help?.let { stringResource(it) },
        ) { onEvent(UsageUiEvent.Looked(profile)) }
    }
    state.preview?.let { Preview(it, state.units) }
}

@Composable
private fun Preview(
    preview: UsagePreview,
    units: Units,
) {
    SectionTitle(R.string.usage_changes)
    preview.changes.forEach { (entry, before, after) ->
        val title = listOfNotNull(entry.group, entry.title).map { stringResource(it) }
        val change = listOf(before, after).map { entry.valueText(it, units) }
        ListItem(
            supportingContent = {
                Text(stringResource(R.string.usage_change, change[0], change[1]))
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) { Text(title.joinToString(": ")) }
    }
    val notes =
        listOfNotNull(
            R.string.usage_no_changes.takeIf { preview.changes.isEmpty() },
            R.string.usage_alerts.takeIf { preview.profile == UsageProfile.LIVESTOCK },
            R.string.usage_outing.takeIf { preview.turnsOnOutingMode },
            R.string.usage_collars.takeIf { preview.changesNewCollars },
            R.string.usage_animals.takeIf { preview.changes.isNotEmpty() },
        )
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
        notes.forEach { Text(stringResource(it)) }
    }
}

@Composable
private fun Buttons(
    state: UsageUiState.Content,
    onEvent: (UsageUiEvent) -> Unit,
    onContinue: (() -> Unit)?,
) {
    // After an undo there is nothing to try again but the undo, and its button is still there.
    val again = if (state.preview == null) UsageUiEvent.Undone else UsageUiEvent.Chosen
    state.error?.let { error -> Problem(error) { onEvent(again) } }
    val wide = Modifier.fillMaxWidth()
    if (state.preview != null) {
        ActionButtonLarge(stringResource(R.string.usage_apply), { onEvent(UsageUiEvent.Chosen) }, wide)
    }
    if (onContinue == null) return
    if (state.preview == null && state.current != UsageProfile.CUSTOM) {
        ActionButtonLarge(stringResource(R.string.usage_continue), onContinue, wide)
    } else {
        TextButton(onContinue, Modifier.heightIn(min = TouchTarget.Critical)) {
            Text(stringResource(R.string.usage_later), style = MaterialTheme.typography.titleMedium)
        }
    }
}
