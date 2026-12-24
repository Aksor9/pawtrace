package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

public class InMemoryNodeRepository : NodeRepository {
    private val nodesByNum = MutableStateFlow(emptyMap<NodeNum, Node>())
    private val history = MutableStateFlow(emptyList<NodeAssignment>())

    /** In a real storage, the positions are in the same transaction. */
    internal var onForgotten: (before: Instant, forgotten: Set<NodeNum>) -> Unit = { _, _ -> }

    override val nodes: Flow<List<Node>> = nodesByNum.map { all -> all.values.sortedBy { it.num.value } }

    override val assignments: Flow<List<NodeAssignment>> = history

    override suspend fun update(node: Node): AppResult<Unit> =
        nodesByNum.put(node.num, nodesByNum.value[node.num]?.updatedWith(node) ?: node)

    override suspend fun setHidden(
        num: NodeNum,
        hidden: Boolean,
    ): AppResult<Unit> = nodesByNum.edit(num, "node") { it.copy(hidden = hidden) }

    override suspend fun assign(
        subjectId: SubjectId,
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit> {
        if (num !in nodesByNum.value) return AppResult.Err(AppError.NotFound("node"))
        if (subjectOf(num) != subjectId) {
            end(at) { it.nodeNum == num || it.subjectId == subjectId }
            history.update { it + NodeAssignment(subjectId, num, at) }
        }
        return DONE
    }

    override suspend fun unassign(
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit> {
        if (subjectOf(num) == null) return AppResult.Err(AppError.NotFound("assignment"))
        end(at) { it.nodeNum == num }
        return DONE
    }

    override suspend fun forgetUnassigned(
        before: Instant,
        kept: Set<NodeNum>,
    ): AppResult<Unit> {
        val known = kept + history.value.map { it.nodeNum }
        val forgotten =
            nodesByNum.value.values
                .filter { !it.hidden && it.num !in known && it.lastHeardAt.let { at -> at == null || at < before } }
                .map { it.num }
                .toSet()
        nodesByNum.update { it - forgotten }
        onForgotten(before, forgotten)
        return DONE
    }

    override suspend fun subjectOf(num: NodeNum): SubjectId? =
        history.value.find { it.isActive && it.nodeNum == num }?.subjectId

    private fun end(
        at: Instant,
        which: (NodeAssignment) -> Boolean,
    ) = history.update { all -> all.map { if (it.isActive && which(it)) it.copy(unassignedAt = at) else it } }
}
