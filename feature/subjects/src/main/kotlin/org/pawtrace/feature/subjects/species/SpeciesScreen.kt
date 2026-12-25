package org.pawtrace.feature.subjects.species

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.NumberField
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.feature.subjects.R
import org.pawtrace.feature.subjects.edit.DialogButton
import org.pawtrace.feature.subjects.edit.IconChoices
import org.pawtrace.feature.subjects.edit.SectionTitle
import kotlin.uuid.Uuid
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun SpeciesRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SpeciesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // It is null inside for a new species.
    var editing by remember { mutableStateOf<Editing?>(null) }
    SpeciesScreen(state, onBack, { editing = Editing(it) }, { viewModel.onEvent(SpeciesUiEvent.Retried) }, modifier)
    editing?.let { SpeciesDialog(it.species, state.globalMaxSpeedKmh, viewModel::onEvent) { editing = null } }
}

private class Editing(
    val species: Species?,
)

/**
 * @param onEdit opens a species, or a new one if there is none.
 * @param onRetry makes again the change that failed.
 */
@Composable
internal fun SpeciesScreen(
    state: SpeciesUiState,
    onBack: () -> Unit,
    onEdit: (Species?) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.species_title), onBack = onBack)
    Box(Modifier.weight(1f)) {
        if (state.isLoading) SkeletonList() else Catalogue(state, onEdit, onRetry)
    }
    if (!state.isLoading) {
        ActionButtonLarge(
            stringResource(R.string.species_add),
            { onEdit(null) },
            Modifier.fillMaxWidth().padding(Spacing.Medium),
            icon = painterResource(DesignR.drawable.ic_add),
        )
    }
}

@Composable
private fun Catalogue(
    state: SpeciesUiState,
    onEdit: (Species?) -> Unit,
    onRetry: () -> Unit,
) = LazyColumn(Modifier.fillMaxWidth()) {
    state.error?.let { error ->
        item("error") { Box(Modifier.padding(Spacing.Medium)) { Problem(error) { onRetry() } } }
    }
    items(state.species, key = { it.id.value }) { species ->
        ListItem(
            onClick = { onEdit(species) },
            leadingContent = { SubjectIcons.painter(species.iconKey)?.let { Icon(it, contentDescription = null) } },
            supportingContent = {
                val speed = species.maxSpeedKmh ?: state.globalMaxSpeedKmh
                Text(stringResource(R.string.species_speed_value, speed))
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) { Text(species.name) }
    }
}

@Composable
internal fun SpeciesDialog(
    species: Species?,
    globalMaxSpeedKmh: Int,
    onEvent: (SpeciesUiEvent) -> Unit,
    onClose: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(species?.name.orEmpty()) }
    var iconKey by rememberSaveable { mutableStateOf(species?.iconKey ?: SubjectIcons.PAW) }
    var speed by rememberSaveable { mutableStateOf(species?.maxSpeedKmh?.toString().orEmpty()) }
    val maxSpeedKmh = speed.toIntOrNull()?.takeIf(Defaults.STATS_MAX_SPEED_KMH::accepts)
    val isSpeedWrong = speed.isNotEmpty() && maxSpeedKmh == null
    val tell = { event: SpeciesUiEvent ->
        onEvent(event)
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (species == null) R.string.species_new else R.string.species_change)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.Medium)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
                SectionTitle(R.string.icon)
                IconChoices(iconKey, name = null) { iconKey = it }
                Text(stringResource(R.string.species_speed_help, globalMaxSpeedKmh))
                NumberField(
                    speed,
                    stringResource(R.string.species_speed),
                    Defaults.STATS_MAX_SPEED_KMH.range,
                    isSpeedWrong,
                ) { speed = it }
                if (species != null) DeleteSpecies { tell(SpeciesUiEvent.Deleted(species.id)) }
            }
        },
        confirmButton = {
            DialogButton(R.string.subjects_save, isEnabled = name.isNotBlank() && !isSpeedWrong) {
                val id = species?.id ?: SpeciesId(Uuid.random().toString())
                tell(SpeciesUiEvent.Saved(Species(id, name.trim(), iconKey, maxSpeedKmh)))
            }
        },
        dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
    )
}

/** It needs no confirmation: a species in use can not be deleted, and any other is easy to write again. */
@Composable
private fun DeleteSpecies(onClick: () -> Unit) =
    TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum)) {
        Text(stringResource(R.string.species_delete), color = MaterialTheme.colorScheme.error)
    }
