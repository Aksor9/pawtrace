package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.domain.repository.CollarCopyRepository
import org.pawtrace.core.model.NodeNum

public class InMemoryCollarCopyRepository(
    vararg copies: CollarCopy,
) : CollarCopyRepository {
    private val byNode = MutableStateFlow(copies.associateBy { it.node })

    override val copies: Flow<List<CollarCopy>> =
        byNode.map { all -> all.values.sortedWith(compareByDescending(CollarCopy::savedAt).thenBy { it.node.value }) }

    override suspend fun save(copy: CollarCopy): AppResult<Unit> {
        val known = byNode.value[copy.node]
        return if (known == null || copy.savedAt >= known.savedAt) byNode.put(copy.node, copy) else AppResult.Ok(Unit)
    }

    override suspend fun update(
        node: NodeNum,
        change: (CollarCopy) -> CollarCopy,
    ): AppResult<Unit> = byNode.value[node]?.let { byNode.put(node, change(it)) } ?: AppResult.Ok(Unit)
}
