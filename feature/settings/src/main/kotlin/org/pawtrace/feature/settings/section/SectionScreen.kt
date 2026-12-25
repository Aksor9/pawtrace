package org.pawtrace.feature.settings.section

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.settings.ToggleSetting
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.settings.R
import org.pawtrace.feature.settings.entry.SettingsSection
import org.pawtrace.feature.settings.entry.valueText

@Composable
fun SectionRoute(
    section: SettingsSection,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SectionViewModel = hiltViewModel<SectionViewModel, SectionViewModel.Factory> { it.create(section) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SectionScreen(state, viewModel::onEvent, onBack, modifier)
}

@Composable
internal fun SectionScreen(
    state: SectionUiState,
    onEvent: (SectionUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(state.section.title), onBack = onBack)
    when (state) {
        is SectionUiState.Loading -> SkeletonList()
        is SectionUiState.Content -> Content(state, onEvent)
    }
}

@Composable
private fun Content(
    state: SectionUiState.Content,
    onEvent: (SectionUiEvent) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        state.problem?.let { problem ->
            Box(Modifier.padding(Spacing.Medium)) { Problem(problem.error) { onEvent(problem.request) } }
        }
        @StringRes var group: Int? = null
        state.rows.forEach { row ->
            val entry = row.entry
            if (entry.group != group) entry.group?.let { SectionTitle(it) }
            group = entry.group
            Item(row, state.units, onEvent) { editing = entry.setting.key }
        }
    }
    state.rows.find { it.entry.setting.key == editing }?.let { row ->
        Editor(row, state.units, onClose = { editing = null }) { text ->
            editing = null
            onEvent(SectionUiEvent.Changed(row.entry.setting, text))
        }
    }
}

@Composable
private fun Item(
    row: SettingRow,
    units: Units,
    onEvent: (SectionUiEvent) -> Unit,
    onEdit: () -> Unit,
) {
    val entry = row.entry
    val title = stringResource(entry.title)
    val help = entry.help?.let { stringResource(it) }
    val default = entry.valueText(row.default, units)
    val changed = stringResource(R.string.settings_changed, default).takeIf { row.isChanged && row.hasUsualValue }
    if (entry.setting is ToggleSetting) {
        val texts = listOfNotNull(help, changed).joinToString("\n").ifEmpty { null }
        SwitchRow(title, row.text.toBoolean(), texts) { onEvent(SectionUiEvent.Changed(entry.setting, "$it")) }
    } else {
        val value =
            if (row.isChanged) {
                entry.valueText(
                    row.text,
                    units,
                )
            } else {
                stringResource(R.string.settings_by_default, default)
            }
        ListItem(
            onClick = onEdit,
            supportingContent = {
                Column {
                    Text(value)
                    listOfNotNull(changed, help).forEach { Text(it) }
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) { Text(title) }
    }
}
