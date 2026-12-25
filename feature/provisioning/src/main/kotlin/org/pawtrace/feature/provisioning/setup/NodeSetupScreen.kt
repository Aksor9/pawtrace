package org.pawtrace.feature.provisioning.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.ErrorState
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.help
import org.pawtrace.core.designsystem.format.title
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.provisioning.NodeChange
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.domain.provisioning.TemplateLimit
import org.pawtrace.feature.provisioning.Block
import org.pawtrace.feature.provisioning.Changes
import org.pawtrace.feature.provisioning.NotKept
import org.pawtrace.feature.provisioning.R
import org.pawtrace.feature.provisioning.help
import org.pawtrace.feature.provisioning.setup.NodeSetupUiState.Content
import org.pawtrace.feature.provisioning.text
import org.pawtrace.feature.provisioning.title
import org.pawtrace.core.designsystem.R as DesignR

@Composable
internal fun NodeSetupScreen(
    state: NodeSetupUiState,
    onEvent: (NodeSetupUiEvent) -> Unit,
    links: NodeSetupLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.setup), onBack = links.onBack)
    when (state) {
        is NodeSetupUiState.Loading -> SkeletonList()
        is NodeSetupUiState.NotConnected -> NoNode(links.onOpenGateways)
        is NodeSetupUiState.Unread -> ErrorState(state.error, { onEvent(NodeSetupUiEvent.ReadAgainClicked) })
        is Content -> Setup(state, onEvent, links)
    }
}

@Composable
private fun NoNode(onOpenGateways: () -> Unit) =
    EmptyState(
        stringResource(R.string.setup_no_node),
        stringResource(R.string.setup_no_node_text),
        icon = painterResource(DesignR.drawable.ic_signal),
    ) { ActionButtonLarge(stringResource(R.string.setup_open_gateways), onOpenGateways) }

@Composable
private fun Setup(
    content: Content,
    onEvent: (NodeSetupUiEvent) -> Unit,
    links: NodeSetupLinks,
) = Column {
    val scroll = rememberScrollState()
    val isDone = content.progress is SetupProgress.Done
    // How it went is at the top, and the button was at the end.
    LaunchedEffect(isDone) { if (isDone) scroll.animateScrollTo(0) }
    // The first time, whoever gets to the button has gone through what it writes.
    val isFirst = content.progress is SetupProgress.None
    val footer = @Composable {
        SetupFooter(content, onEvent, links.onBack, Modifier.fillMaxWidth().padding(Spacing.Medium))
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
        NodeTitle(content)
        if (isDone) Result(content)
        // What is written can not change in the middle.
        if (!content.progress.isBusy) {
            content.region?.let { Region(it) { code -> onEvent(NodeSetupUiEvent.RegionChosen(code)) } }
            if (!content.hasGroup) NoGroup(links.onOpenGroup)
            Templates(content.template, onEvent, links.onEditTemplate)
        }
        if (!isDone) Changes(content.plan)
        if (content.leavesCollarsBehind) Block { Notice(stringResource(R.string.setup_collars_too)) }
        if (isFirst) footer()
    }
    if (!isFirst) footer()
}

@Composable
private fun NodeTitle(content: Content) =
    Column(Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.Small)) {
        Text(
            content.name ?: stringResource(DesignR.string.node_nameless),
            Modifier.semantics {
                heading()
            },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            content.model ?: stringResource(R.string.setup_unknown_model),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

@Composable
private fun NoGroup(onOpenGroup: () -> Unit) =
    Block {
        Notice(stringResource(R.string.setup_no_group))
        OutlinedButton(onOpenGroup, Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical)) {
            Text(stringResource(R.string.setup_create_group), style = MaterialTheme.typography.titleMedium)
        }
    }

@Composable
private fun Templates(
    chosen: NodeTemplate,
    onEvent: (NodeSetupUiEvent) -> Unit,
    onEdit: (NodeTemplate) -> Unit,
) = Column {
    SectionTitle(R.string.setup_what)
    Column(Modifier.selectableGroup()) {
        NodeTemplate.entries.forEach { template ->
            ChoiceRow(stringResource(template.title), isChosen = template == chosen, stringResource(template.help)) {
                onEvent(NodeSetupUiEvent.TemplateChosen(template))
            }
        }
    }
    TextButton({ onEdit(chosen) }, Modifier.padding(horizontal = Spacing.Small).heightIn(min = TouchTarget.Critical)) {
        Text(stringResource(R.string.setup_edit_template), style = MaterialTheme.typography.titleMedium)
    }
}

/** What the node has after it restarted. */
@Composable
private fun Result(content: Content) =
    Block {
        if (content.plan.changes.isEmpty()) {
            Text(stringResource(R.string.setup_kept), style = MaterialTheme.typography.titleMedium)
        } else {
            NotKept(content.plan.changes)
            if (content.isChannelPublic) Text(stringResource(R.string.setup_public_channel))
        }
    }
