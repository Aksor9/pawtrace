package org.pawtrace.core.domain.mesh

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.protocol.ProtocolProfile

/** How a search for nodes goes. */
public data class NodeSearch(
    public val isRunning: Boolean = false,
    /** `null` until the first search. */
    public val found: List<NearbyGateway>? = null,
    public val error: AppError? = null,
)

/** Looks for the nodes that are close to the phone when the user asks for it (RF-CON-01). */
public class NodeFinder(
    private val scope: CoroutineScope,
    private val mesh: MeshGateway,
    private val profile: ProtocolProfile,
) {
    private val mutableSearch = MutableStateFlow(NodeSearch())
    private var job: Job? = null

    public val search: StateFlow<NodeSearch> = mutableSearch.asStateFlow()

    /** From the beginning, also if it was already looking. */
    public fun start() {
        job?.cancel()
        job =
            scope.launch {
                mutableSearch.value = NodeSearch(isRunning = true, found = emptyList())
                mesh
                    .search(profile)
                    .onCompletion { mutableSearch.update { it.copy(isRunning = false) } }
                    .collect(::show)
            }
    }

    /** What it has found stays. */
    public fun stop() {
        job?.cancel()
    }

    private fun show(result: AppResult<List<NearbyGateway>>) =
        mutableSearch.update {
            when (result) {
                is AppResult.Ok -> it.copy(found = result.value)
                is AppResult.Err -> NodeSearch(error = result.error)
            }
        }
}
