package org.pawtrace.feature.subjects.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.SubjectInks
import org.pawtrace.core.designsystem.theme.SubjectPalette
import org.pawtrace.core.designsystem.theme.SubjectPaletteNames
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.feature.subjects.R
import org.pawtrace.core.designsystem.R as DesignR

/** The colour of the animal, with a warning if it is hard to see (RF-ANI-06). */
@Composable
internal fun ColorSection(
    form: EditSubjectUiState.Form,
    actions: EditSubjectActions,
) = Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    val chosen = ColorArgb(form.draft.color)
    val choose = { color: ColorArgb -> actions.onEvent(EditSubjectUiEvent.ColorChosen(color)) }
    SectionTitle(R.string.color)
    FlowRow(
        Modifier.selectableGroup(),
        Arrangement.spacedBy(Spacing.Small),
        Arrangement.spacedBy(Spacing.Small),
    ) {
        SubjectPalette.zip(SubjectPaletteNames).forEach { (color, name) ->
            Swatch(color, stringResource(name), color == chosen) { choose(color) }
        }
        if (chosen !in SubjectPalette) Swatch(chosen, stringResource(R.string.color_own), isChosen = true) {}
    }
    FormButton(R.string.color_other) { actions.openDialog(EditSubjectDialog.ChooseColor) }
    form.betterColor?.let { better ->
        Notice(stringResource(R.string.color_warning))
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(SWATCH).background(Color(better.value), CircleShape).clearAndSetSemantics {})
            FormButton(R.string.color_better) { choose(better) }
        }
    }
}

/**
 * A colour that can be chosen. It is the only thing that has its true colour in the night theme too,
 * because in red nobody could choose it.
 */
@Composable
private fun Swatch(
    color: ColorArgb,
    name: String,
    isChosen: Boolean,
    onClick: () -> Unit,
) = Choice(name, isChosen, onClick, Color(color.value)) {
    if (isChosen) {
        val ink = SubjectInks(light = Color.White).over(Color(color.value))
        Icon(painterResource(DesignR.drawable.ic_check), contentDescription = null, tint = ink)
    }
}

/** What is drawn inside the marker of the animal. */
@Composable
internal fun IconSection(
    form: EditSubjectUiState.Form,
    onChoose: (String) -> Unit,
) = Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    SectionTitle(R.string.icon)
    IconChoices(form.draft.iconKey, form.draft.name, onChoose)
}

/** @param name the animal whose initial is one of the icons, or `null` if there is no such choice. */
@Composable
internal fun IconChoices(
    chosenKey: String,
    name: String?,
    onChoose: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        Arrangement.spacedBy(Spacing.Small),
        Arrangement.spacedBy(Spacing.Small),
    ) {
        SubjectIcons.all.filter { name != null || it.key != SubjectIcons.INITIAL }.forEach { icon ->
            val isChosen = icon.key == chosenKey
            val background = if (isChosen) colors.primary else colors.surfaceContainer
            val ink = if (isChosen) colors.onPrimary else colors.onSurface
            Choice(stringResource(icon.label), isChosen, { onChoose(icon.key) }, background) {
                val painter = SubjectIcons.painter(icon.key)
                if (painter == null) {
                    val initial = name?.trim()?.ifEmpty { null } ?: stringResource(R.string.icon_example)
                    Text(initial.take(1).uppercase(), color = ink, style = MaterialTheme.typography.titleLarge)
                } else {
                    Icon(painter, contentDescription = null, tint = ink)
                }
            }
        }
    }
}

/** One of several circles, of which one is chosen. */
@Composable
private fun Choice(
    name: String,
    isChosen: Boolean,
    onClick: () -> Unit,
    background: Color,
    content: @Composable () -> Unit,
) = Box(
    Modifier
        .size(SWATCH)
        .clip(CircleShape)
        .background(background)
        .border(if (isChosen) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        .selectable(isChosen, role = Role.RadioButton, onClick = onClick)
        .semantics { contentDescription = name },
    Alignment.Center,
) { content() }

private val SWATCH = TouchTarget.Minimum
