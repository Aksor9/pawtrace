package org.pawtrace.feature.subjects.nodes

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.nodes.NodeFilter
import org.pawtrace.core.domain.nodes.NodeOrder
import org.pawtrace.core.domain.nodes.NodeSelection
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes

@Immutable
data class NodesUiState(
    val isLoading: Boolean = true,
    /** Those that the user asks for, in their order. */
    val nodes: List<NodeItem> = emptyList(),
    val selection: NodeSelection = NodeSelection(),
    /** There are others, that the filters leave out. */
    val hasOthers: Boolean = false,
    val heardWithinMin: Int = 0,
)

sealed interface NodesUiEvent {
    data class FilterToggled(
        val filter: NodeFilter,
    ) : NodesUiEvent

    data class OrderChosen(
        val order: NodeOrder,
    ) : NodesUiEvent

    data object FiltersCleared : NodesUiEvent
}

/** The nodes that the mesh has brought (RF-NOD-02). */
@HiltViewModel
class NodesViewModel
    @Inject
    constructor(
        directory: NodeDirectory,
        settings: SettingsRepository,
        clock: Clock,
    ) : ViewModel() {
        private val selection = MutableStateFlow(NodeSelection())

        val state: StateFlow<NodesUiState> =
            combine(
                directory.nodes,
                selection,
                settings.settings,
                FreshnessTicker(clock, settings.settings).ticks,
            ) { all, selection, global, _ ->
                val now = clock.now()
                val heardWithinMin = global[Defaults.UI_NODES_HEARD_WITHIN_MIN]
                val chosen = selection.of(all, recent = now - heardWithinMin.minutes)
                NodesUiState(
                    isLoading = false,
                    nodes = chosen.map { it.toItem(now, global) },
                    selection = selection,
                    hasOthers = chosen.size < all.count { !it.node.hidden },
                    heardWithinMin = heardWithinMin,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), NodesUiState())

        fun onEvent(event: NodesUiEvent) =
            selection.update {
                when (event) {
                    is NodesUiEvent.FilterToggled -> it.toggled(event.filter)
                    is NodesUiEvent.OrderChosen -> it.copy(order = event.order)
                    is NodesUiEvent.FiltersCleared -> it.copy(filters = emptySet())
                }
            }

        private companion object {
            /** Long enough to turn the phone. */
            const val LINGER_MS = 5000L
        }
    }
