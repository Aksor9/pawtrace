package org.pawtrace.feature.subjects.nodes

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId

@Immutable
data class NodeUiState(
    /** `null` while it loads. */
    val item: NodeItem? = null,
    /** Who could wear it, by name. */
    val candidates: List<Candidate> = emptyList(),
    val error: AppError? = null,
)

/** An animal, with the node that it would leave. */
@Immutable
data class Candidate(
    val subject: Subject,
    val current: KnownNode? = null,
)

sealed interface NodeUiEvent {
    /** What the user asks to store. */
    sealed interface Change : NodeUiEvent

    data class Assigned(
        val id: SubjectId,
    ) : Change

    data object TakenOff : Change

    /** It is still the same node. */
    data object KeyTrusted : Change

    data object HideConfirmed : Change

    /** The change that failed, once more. */
    data object Retried : NodeUiEvent
}

sealed interface NodeUiEffect {
    /** There is nothing else to see of this node. */
    data object Close : NodeUiEffect
}

/** One node: who wears it, and whether it is worth seeing (RF-ANI-02, RF-NOD-03). */
@HiltViewModel(assistedFactory = NodeViewModel.Factory::class)
class NodeViewModel
    @AssistedInject
    constructor(
        /** As in [NodeNum]. */
        @Assisted number: Long,
        directory: NodeDirectory,
        subjects: SubjectRepository,
        private val nodes: NodeRepository,
        settings: SettingsRepository,
        private val clock: Clock,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(number: Long): NodeViewModel
        }

        private val num = NodeNum(number)

        private class Failure(
            val change: NodeUiEvent.Change,
            val error: AppError,
        )

        private val failure = MutableStateFlow<Failure?>(null)
        private val closing = Channel<NodeUiEffect>(Channel.CONFLATED)
        val effects: Flow<NodeUiEffect> = closing.receiveAsFlow()

        val state: StateFlow<NodeUiState> =
            combine(
                directory.nodes,
                subjects.subjects,
                settings.settings,
                failure,
                FreshnessTicker(clock, settings.settings).ticks,
            ) { all, subjects, global, failure, _ ->
                val known = all.find { it.node.num == num }
                // It was forgotten, or it belonged to a demo that is over.
                if (known == null) closing.send(NodeUiEffect.Close)
                val worn = all.associateBy { it.wearer?.id }
                NodeUiState(
                    item = known?.toItem(clock.now(), global),
                    candidates = subjects.filterNot { it.archived }.map { Candidate(it, worn[it.id]) },
                    error = failure?.error,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), NodeUiState())

        fun onEvent(event: NodeUiEvent) {
            val change = event as? NodeUiEvent.Change ?: failure.value?.change ?: return
            viewModelScope.launch {
                val result =
                    when (change) {
                        is NodeUiEvent.Assigned -> nodes.assign(change.id, num, clock.now())
                        is NodeUiEvent.KeyTrusted -> nodes.trustNewKey(num, clock.now())
                        is NodeUiEvent.TakenOff -> nodes.unassign(num, clock.now())
                        is NodeUiEvent.HideConfirmed -> hide()
                    }
                failure.value = (result as? AppResult.Err)?.let { Failure(change, it.error) }
            }
        }

        private suspend fun hide(): AppResult<Unit> =
            nodes.setHidden(num, hidden = true).also {
                if (it is AppResult.Ok) closing.send(NodeUiEffect.Close)
            }

        private companion object {
            /** Long enough to turn the phone. */
            const val LINGER_MS = 5000L
        }
    }
