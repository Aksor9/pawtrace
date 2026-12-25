package org.pawtrace.feature.settings.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.feature.settings.LinkRow
import org.pawtrace.feature.settings.R
import org.pawtrace.feature.settings.SettingsLinks
import org.pawtrace.feature.settings.usage.label

@Composable
fun SettingsRoute(
    links: SettingsLinks,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(state, viewModel::onEvent, links, modifier)
}

@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
    links: SettingsLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.settings_title), onBack = links.onBack)
    when (state) {
        is SettingsUiState.Loading -> SkeletonList()
        is SettingsUiState.Content -> Content(state, onEvent, links)
    }
}

@Composable
private fun Content(
    state: SettingsUiState.Content,
    onEvent: (SettingsUiEvent) -> Unit,
    links: SettingsLinks,
) = Column(Modifier.verticalScroll(rememberScrollState())) {
    LinkRow(stringResource(R.string.usage_title), stringResource(state.usage.label), links.onOpenUsage)
    HorizontalDivider()
    state.sections.forEach { section ->
        LinkRow(stringResource(section.title), stringResource(section.summary)) { links.onOpenSection(section) }
    }
    HorizontalDivider()
    val switch = { isAdvanced: Boolean -> onEvent(SettingsUiEvent.AdvancedSwitched(isAdvanced)) }
    state.error?.let { error ->
        Box(Modifier.padding(Spacing.Medium)) { Problem(error) { switch(!state.isAdvanced) } }
    }
    SwitchRow(
        stringResource(R.string.settings_advanced),
        state.isAdvanced,
        stringResource(R.string.settings_advanced_help),
        onChange = switch,
    )
    if (state.isAdvanced) {
        LinkRow(
            stringResource(R.string.protocol_title),
            stringResource(R.string.protocol_summary),
            links.onOpenProtocol,
        )
    }
    HorizontalDivider()
    LinkRow(stringResource(R.string.privacy_title), stringResource(R.string.privacy_summary), links.onOpenPrivacy)
    LinkRow(stringResource(R.string.about_title), stringResource(R.string.about_summary), links.onOpenAbout)
}
