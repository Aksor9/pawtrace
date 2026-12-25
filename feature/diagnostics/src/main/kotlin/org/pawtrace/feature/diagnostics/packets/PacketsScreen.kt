package org.pawtrace.feature.diagnostics.packets

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.secondText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketFilter
import org.pawtrace.core.domain.diagnostics.PacketKind
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.model.NodeNum
import org.pawtrace.feature.diagnostics.R

@Composable
fun PacketsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PacketsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PacketsScreen(state, viewModel::onEvent, onBack, modifier)
}

@Composable
internal fun PacketsScreen(
    state: PacketsUiState,
    onEvent: (PacketsUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.packets_title), onBack = onBack)
    when (state) {
        is PacketsUiState.Loading -> SkeletonList()
        is PacketsUiState.Content -> Content(state) { onEvent(PacketsUiEvent.FilterChanged(it)) }
    }
}

@Composable
private fun Content(
    state: PacketsUiState.Content,
    onFilter: (PacketFilter) -> Unit,
) = LazyColumn(Modifier.fillMaxSize()) {
    item { Filters(state, onFilter) }
    if (state.packets.isEmpty()) {
        item {
            val isAll = state.filter == PacketFilter()
            EmptyState(
                stringResource(if (isAll) R.string.packets_empty else R.string.packets_none),
                stringResource(if (isAll) R.string.packets_empty_text else R.string.packets_none_text),
            )
        }
    }
    items(state.packets) {
        Packet(it, state.names)
        HorizontalDivider()
    }
    if (state.isCut) item { Text(stringResource(R.string.packets_cut), Modifier.padding(Spacing.Medium)) }
}

@Composable
private fun Packet(
    packet: PacketRecord,
    names: Map<NodeNum, String>,
) = Column(
    Modifier
        .fillMaxWidth()
        .heightIn(min = TouchTarget.Critical)
        .padding(horizontal = Spacing.Medium, vertical = Spacing.Small)
        .semantics(mergeDescendants = true) {},
) {
    fun nameOf(node: NodeNum) = names[node] ?: node.userId
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
        Text(stringResource(packet.kind.text), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(packet.direction.text))
        Text(LocalContext.current.secondText(packet.at))
    }
    Text(
        stringResource(
            R.string.packet_way,
            packet.source?.let(::nameOf) ?: stringResource(R.string.packet_own),
            packet.destination?.let(::nameOf) ?: stringResource(R.string.packet_all),
        ),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
        val (snr, rssi, hops) = packet.reception
        packet.port?.let { Detail(stringResource(R.string.packet_port, it)) }
        Detail(pluralStringResource(R.plurals.packet_size, packet.sizeBytes, packet.sizeBytes))
        rssi?.let { Detail(stringResource(R.string.packet_rssi, it)) }
        snr?.let { Detail(stringResource(R.string.packet_snr, it)) }
        hops?.let { Detail(pluralStringResource(R.plurals.packet_hops, it, it)) }
    }
}

@Composable
private fun Detail(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

internal val PacketDirection.text: Int
    @StringRes get() =
        when (this) {
            PacketDirection.RECEIVED -> R.string.packet_received
            PacketDirection.SENT -> R.string.packet_sent
        }

internal val PacketKind.text: Int
    @StringRes get() =
        when (this) {
            PacketKind.POSITION -> R.string.packet_position
            PacketKind.NODE_INFO -> R.string.packet_node_info
            PacketKind.TELEMETRY -> R.string.packet_telemetry
            PacketKind.TEXT -> R.string.packet_text
            PacketKind.ROUTING -> R.string.packet_routing
            PacketKind.ADMIN -> R.string.packet_admin
            PacketKind.ENCRYPTED -> R.string.packet_encrypted
            PacketKind.OTHER -> R.string.packet_other
        }
