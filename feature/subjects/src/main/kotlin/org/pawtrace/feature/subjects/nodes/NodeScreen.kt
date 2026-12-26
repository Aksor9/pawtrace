package org.pawtrace.feature.subjects.nodes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.BatteryBadge
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.model.NodeNum
import org.pawtrace.feature.subjects.R
import org.pawtrace.feature.subjects.edit.DialogButton
import org.pawtrace.feature.subjects.edit.FormButton

@Composable
fun NodeRoute(
    num: NodeNum,
    onBack: () -> Unit,
    onOpenAccess: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NodeViewModel = hiltViewModel<NodeViewModel, NodeViewModel.Factory> { it.create(num.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onBack)
    var dialog by remember { mutableStateOf<NodeDialog?>(null) }
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    NodeScreen(state, viewModel::onEvent, NodeLinks(onBack, onOpenAccess) { dialog = it }, modifier)
    when (dialog) {
        NodeDialog.CHOOSE_ANIMAL -> WearerDialog(state, viewModel::onEvent) { dialog = null }
        NodeDialog.HIDE -> HideDialog(viewModel::onEvent) { dialog = null }
        null -> Unit
    }
}

internal enum class NodeDialog { CHOOSE_ANIMAL, HIDE }

/** Where the screen of a node leads. */
internal class NodeLinks(
    val onBack: () -> Unit,
    val onOpenAccess: () -> Unit,
    val onOpenDialog: (NodeDialog) -> Unit,
)

@Composable
internal fun NodeScreen(
    state: NodeUiState,
    onEvent: (NodeUiEvent) -> Unit,
    links: NodeLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val item = state.item
    TitleBar(
        item
            ?.known
            ?.node
            ?.displayName
            .orEmpty(),
        onBack = links.onBack,
    )
    if (item == null) {
        SkeletonList()
    } else {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(vertical = Spacing.Medium),
            Arrangement.spacedBy(Spacing.Medium),
        ) {
            Wearer(item)
            if (item.known.isSuspect) {
                Column(Modifier.padding(horizontal = Spacing.Medium)) {
                    NewKeyWarning(item.known) { onEvent(NodeUiEvent.KeyTrusted) }
                }
            }
            if (item.known.isOpen && item.known.wearer != null) {
                Column(Modifier.padding(horizontal = Spacing.Medium)) {
                    Warning(
                        stringResource(R.string.node_open),
                        stringResource(R.string.node_access),
                        links.onOpenAccess,
                    )
                }
            }
            state.error?.let {
                Column(Modifier.padding(horizontal = Spacing.Medium)) {
                    Problem(it) { onEvent(NodeUiEvent.Retried) }
                }
            }
            Actions(item, hasCandidates = state.candidates.isNotEmpty(), onEvent, links)
            NodeSheet(item, state.hardware)
        }
    }
}

@Composable
private fun Wearer(item: NodeItem) =
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
        Alignment.CenterVertically,
    ) {
        WearerAvatar(item.known.wearer)
        Column(Modifier.weight(1f)) {
            Text(wearerText(item.known.wearer), style = MaterialTheme.typography.titleMedium)
            if (item.known.isGateway) Text(stringResource(R.string.node_gateway))
        }
        item.known.node.batteryPct
            ?.let { BatteryBadge(it, item.isBatteryLow) }
    }

@Composable
private fun Actions(
    item: NodeItem,
    hasCandidates: Boolean,
    onEvent: (NodeUiEvent) -> Unit,
    links: NodeLinks,
) = Column(Modifier.padding(horizontal = Spacing.Medium)) {
    val isWorn = item.known.wearer != null
    if (hasCandidates) {
        ActionButtonLarge(
            stringResource(if (isWorn) R.string.node_move else R.string.node_assign),
            { links.onOpenDialog(NodeDialog.CHOOSE_ANIMAL) },
            Modifier.fillMaxWidth(),
        )
    } else {
        Text(stringResource(R.string.node_no_animals))
    }
    if (isWorn) {
        FormButton(R.string.node_access, links.onOpenAccess)
        FormButton(R.string.node_take_off) { onEvent(NodeUiEvent.TakenOff) }
    } else {
        // Hiding the collar of an animal would leave the user without knowing what it wears.
        FormButton(R.string.node_hide) { links.onOpenDialog(NodeDialog.HIDE) }
    }
}

@Composable
private fun HideDialog(
    onEvent: (NodeUiEvent) -> Unit,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.node_hide_title)) },
    text = { Text(stringResource(R.string.node_hide_text)) },
    confirmButton = {
        DialogButton(R.string.node_hide) {
            onEvent(NodeUiEvent.HideConfirmed)
            onClose()
        }
    },
    dismissButton = { DialogButton(R.string.subjects_cancel, onClick = onClose) },
)
