package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.repository.IntervalRepository
import org.pawtrace.core.model.NodeNum

public class InMemoryIntervalRepository(
    vararg states: IntervalState,
) : IntervalRepository {
    private val byNode = MutableStateFlow(states.associateBy { it.node })

    override val states: Flow<List<IntervalState>> = byNode.map { all -> all.values.sortedBy { it.node.value } }

    override suspend fun find(node: NodeNum): AppResult<IntervalState?> = AppResult.Ok(byNode.value[node])

    override suspend fun save(state: IntervalState): AppResult<Unit> = byNode.put(state.node, state)

    override suspend fun forget(node: NodeNum): AppResult<Unit> {
        byNode.value -= node
        return AppResult.Ok(Unit)
    }
}
