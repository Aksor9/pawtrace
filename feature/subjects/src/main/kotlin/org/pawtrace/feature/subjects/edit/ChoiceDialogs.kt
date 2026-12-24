package org.pawtrace.feature.subjects.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.Species
import org.pawtrace.feature.subjects.R

@Composable
internal fun SpeciesChoice(
    form: EditSubjectUiState.Form,
    actions: DialogActions,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.species)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            form.species.forEach { species ->
                SpeciesRow(species, isChosen = species.id.value == form.draft.speciesId) {
                    actions.onEvent(EditSubjectUiEvent.SpeciesChosen(species.id))
                    onClose()
                }
            }
        }
    },
    confirmButton = {
        DialogButton(R.string.species_edit) {
            onClose()
            actions.onEditSpecies()
        }
    },
    dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
)

@Composable
private fun SpeciesRow(
    species: Species,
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
    SubjectIcons.painter(species.iconKey)?.let { Icon(it, contentDescription = null) }
    Text(species.name)
}

/** Any colour, by its hue, its strength and its brightness. */
@Composable
internal fun ColorChoice(
    current: ColorArgb,
    onEvent: (EditSubjectUiEvent) -> Unit,
    onClose: () -> Unit,
) {
    val start = FloatArray(HSV_PARTS).also { android.graphics.Color.colorToHSV(current.value.toInt(), it) }
    val hue = rememberSliderState(start[0], trackRange = 0f..FULL_TURN)
    val saturation = rememberSliderState(start[1])
    val brightness = rememberSliderState(start[2])
    val color = Color.hsv(hue.value, saturation.value, brightness.value)
    AlertDialog(
        onDismissRequest = onClose,
        icon = { SubjectAvatar("", color, size = 72.dp) },
        title = { Text(stringResource(R.string.color_other)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ColorSlider(R.string.color_hue, hue)
                ColorSlider(R.string.color_saturation, saturation)
                ColorSlider(R.string.color_brightness, brightness)
            }
        },
        confirmButton = {
            DialogButton(R.string.accept) {
                onEvent(EditSubjectUiEvent.ColorChosen(ColorArgb(color.toArgb().toLong() and ARGB)))
                onClose()
            }
        },
        dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
    )
}

@Composable
private fun ColorSlider(
    @StringRes label: Int,
    state: SliderState,
) = Column {
    val name = stringResource(label)
    Text(name)
    Slider(state, onValueChange = { state.value = it }, Modifier.semantics { contentDescription = name })
}

private const val HSV_PARTS = 3
private const val FULL_TURN = 360f
private const val ARGB = 0xFFFFFFFF
