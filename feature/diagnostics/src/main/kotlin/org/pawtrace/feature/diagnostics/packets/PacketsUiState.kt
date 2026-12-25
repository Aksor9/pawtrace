package org.pawtrace.feature.diagnostics.packets

import androidx.compose.runtime.Immutable
import org.pawtrace.core.domain.diagnostics.PacketFilter
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.model.NodeNum

/** What the nodes say to each other, without its content (RF-DIA-01). */
sealed interface PacketsUiState {
    data object Loading : PacketsUiState

    @Immutable
    data class Content(
        /** The newest first. */
        val packets: List<PacketRecord>,
        val filter: PacketFilter = PacketFilter(),
        /** Of the nodes that have one. The rest only have their number. */
        val names: Map<NodeNum, String> = emptyMap(),
        /** There are older ones, and the report has them. */
        val isCut: Boolean = false,
    ) : PacketsUiState
}

sealed interface PacketsUiEvent {
    data class FilterChanged(
        val filter: PacketFilter,
    ) : PacketsUiEvent
}
