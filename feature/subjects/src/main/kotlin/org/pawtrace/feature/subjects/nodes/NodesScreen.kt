package org.pawtrace.feature.subjects.nodes

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.BatteryBadge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.nodes.NodeFilter
import org.pawtrace.core.domain.nodes.NodeOrder
import org.pawtrace.core.model.NodeNum
import org.pawtrace.feature.subjects.R
import org.pawtrace.core.designsystem.R as DesignR

/** @param onOpen opens one node. */
@Composable
fun NodesRoute(
    onOpen: (NodeNum) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NodesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NodesScreen(state, viewModel::onEvent, onOpen, onBack, modifier)
}

@Composable
internal fun NodesScreen(
    state: NodesUiState,
    onEvent: (NodesUiEvent) -> Unit,
    onOpen: (NodeNum) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val hasNodes = state.nodes.isNotEmpty() || state.hasOthers
    TitleBar(stringResource(R.string.nodes), onBack = onBack) {
        if (hasNodes) OrderMenu(state.selection.order) { onEvent(NodesUiEvent.OrderChosen(it)) }
    }
    if (hasNodes) Filters(state) { onEvent(NodesUiEvent.FilterToggled(it)) }
    when {
        state.isLoading -> SkeletonList()
        !hasNodes -> Nothing(R.string.nodes_none, R.string.nodes_none_text)
        state.nodes.isEmpty() -> NothingChosen { onEvent(NodesUiEvent.FiltersCleared) }
        else -> Nodes(state, onOpen)
    }
}

@Composable
private fun Nothing(
    @StringRes title: Int,
    @StringRes text: Int,
    action: (@Composable () -> Unit)? = null,
) = EmptyState(
    stringResource(title),
    stringResource(text),
    Modifier.verticalScroll(rememberScrollState()),
    icon = painterResource(DesignR.drawable.ic_signal),
    action = action,
)

@Composable
private fun NothingChosen(onClear: () -> Unit) =
    Nothing(R.string.nodes_no_match, R.string.nodes_no_match_text) {
        ActionButtonLarge(stringResource(R.string.nodes_clear), onClear)
    }

@Composable
private fun Filters(
    state: NodesUiState,
    onToggle: (NodeFilter) -> Unit,
) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.Medium),
    Arrangement.spacedBy(Spacing.Small),
) {
    NodeFilter.entries.forEach { filter ->
        val text =
            when (filter) {
                NodeFilter.UNASSIGNED -> stringResource(R.string.filter_unassigned)
                NodeFilter.ASSIGNED -> stringResource(R.string.filter_assigned)
                NodeFilter.WITH_GPS -> stringResource(R.string.filter_gps)
                NodeFilter.HEARD_RECENTLY -> stringResource(R.string.filter_recent, state.heardWithinMin)
            }
        FilterChip(
            selected = filter in state.selection.filters,
            onClick = { onToggle(filter) },
            label = { Text(text) },
            modifier = Modifier.heightIn(min = TouchTarget.Minimum),
        )
    }
}

@Composable
private fun OrderMenu(
    chosen: NodeOrder,
    onChoose: (NodeOrder) -> Unit,
) = Box {
    var isOpen by remember { mutableStateOf(false) }
    TextButton({ isOpen = true }, Modifier.heightIn(min = TouchTarget.Minimum)) {
        Text(stringResource(R.string.nodes_order))
    }
    DropdownMenu(isOpen, { isOpen = false }, Modifier.selectableGroup()) {
        NodeOrder.entries.forEach { order ->
            DropdownMenuItem(
                text = { Text(stringResource(order.text)) },
                onClick = {
                    onChoose(order)
                    isOpen = false
                },
                modifier = Modifier.semantics { selected = order == chosen },
                leadingIcon = { RadioButton(order == chosen, onClick = null) },
            )
        }
    }
}

private val NodeOrder.text: Int
    get() =
        when (this) {
            NodeOrder.LAST_HEARD -> R.string.order_heard
            NodeOrder.NAME -> R.string.order_name
            NodeOrder.SIGNAL -> R.string.order_signal
        }

@Composable
private fun Nodes(
    state: NodesUiState,
    onOpen: (NodeNum) -> Unit,
) = LazyColumn(Modifier.fillMaxWidth()) {
    items(state.nodes, key = { it.known.node.num.value }) { item ->
        val node = item.known.node
        ListItem(
            onClick = { onOpen(node.num) },
            leadingContent = { WearerAvatar(item.known.wearer) },
            supportingContent = {
                Column {
                    Text(roleText(item.known))
                    Text(heardText(item))
                    if (item.known.isSuspect) Notice(stringResource(DesignR.string.tracker_suspect))
                    // Only when it explains the order: it says little to who does not know about radios.
                    val snr = node.lastSnr.takeIf { state.selection.order == NodeOrder.SIGNAL }
                    snr?.let { Text(stringResource(R.string.node_signal, it)) }
                }
            },
            trailingContent = { node.batteryPct?.let { BatteryBadge(it, item.isBatteryLow) } },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) { Text(node.displayName) }
    }
}

@Composable
internal fun heardText(item: NodeItem): String =
    item.heardAgo?.let { stringResource(R.string.node_heard, ageText(it)) } ?: stringResource(R.string.node_unheard)
