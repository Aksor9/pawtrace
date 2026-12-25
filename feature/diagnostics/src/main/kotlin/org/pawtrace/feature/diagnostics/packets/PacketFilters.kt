package org.pawtrace.feature.diagnostics.packets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketFilter
import org.pawtrace.core.domain.diagnostics.PacketKind
import org.pawtrace.core.model.NodeNum
import org.pawtrace.feature.diagnostics.R

/** Touching one that is on turns it off. */
@Composable
internal fun Filters(
    state: PacketsUiState.Content,
    onChange: (PacketFilter) -> Unit,
) = Column(Modifier.padding(horizontal = Spacing.Medium)) {
    val filter = state.filter
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        PacketDirection.entries.forEach { direction ->
            val isOn = direction == filter.direction
            Chip(stringResource(direction.text), isOn) {
                onChange(filter.copy(direction = direction.takeUnless { isOn }))
            }
        }
        NodeChip(state) { onChange(filter.copy(node = it)) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        PacketKind.entries.forEach { kind ->
            val isOn = kind == filter.kind
            Chip(stringResource(kind.text), isOn) { onChange(filter.copy(kind = kind.takeUnless { isOn })) }
        }
    }
}

/** The app can know hundreds, so it only offers those that are on the screen. */
@Composable
private fun NodeChip(
    state: PacketsUiState.Content,
    onChoose: (NodeNum?) -> Unit,
) = Box {
    val chosen = state.filter.node
    var isOpen by remember { mutableStateOf(false) }

    fun nameOf(node: NodeNum) = state.names[node] ?: node.userId
    Chip(chosen?.let(::nameOf) ?: stringResource(R.string.packets_node), chosen != null) {
        if (chosen == null) isOpen = true else onChoose(null)
    }
    DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
        state.packets.flatMap { listOfNotNull(it.source, it.destination) }.distinct().sortedBy(::nameOf).forEach {
            DropdownMenuItem(
                { Text(nameOf(it)) },
                onClick = {
                    isOpen = false
                    onChoose(it)
                },
                Modifier.heightIn(min = TouchTarget.Minimum),
            )
        }
    }
}

@Composable
private fun Chip(
    text: String,
    isOn: Boolean,
    onClick: () -> Unit,
) = FilterChip(isOn, onClick, { Text(text) }, Modifier.heightIn(min = TouchTarget.Minimum))
