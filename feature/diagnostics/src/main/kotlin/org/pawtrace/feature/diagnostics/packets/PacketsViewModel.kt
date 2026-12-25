package org.pawtrace.feature.diagnostics.packets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.core.domain.diagnostics.PacketFilter
import org.pawtrace.core.domain.diagnostics.PacketLog
import org.pawtrace.core.domain.repository.NodeRepository
import javax.inject.Inject

@HiltViewModel
class PacketsViewModel
    @Inject
    constructor(
        private val log: PacketLog,
        nodes: NodeRepository,
    ) : ViewModel() {
        private val filter = MutableStateFlow(PacketFilter())

        @OptIn(ExperimentalCoroutinesApi::class)
        private val found = filter.flatMapLatest { wanted -> log.latest(wanted, SHOWN + 1).map { wanted to it } }

        val state: StateFlow<PacketsUiState> =
            combine(found, nodes.nodes) { (filter, packets), nodes ->
                val names = nodes.associate { it.num to it.displayName }
                PacketsUiState.Content(packets.take(SHOWN), filter, names, isCut = packets.size > SHOWN)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), PacketsUiState.Loading)

        fun onEvent(event: PacketsUiEvent) {
            when (event) {
                is PacketsUiEvent.FilterChanged -> filter.value = event.filter
            }
        }

        private companion object {
            /** Nobody reads more on a phone, and each new packet brings all of them again. */
            const val SHOWN = 500
        }
    }
