package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

public class InMemoryNodeRepository : NodeRepository {
    private val nodesByNum = MutableStateFlow(emptyMap<NodeNum, Node>())
    private val history = MutableStateFlow(emptyList<NodeAssignment>())
    private val owned = MutableStateFlow(emptyMap<NodeNum, OwnedCollar>())
    private val obeyed = MutableStateFlow(emptyMap<NodeNum, Set<PublicKey>>())
    private val access = MutableStateFlow(emptyMap<NodeNum, BluetoothState>())

    /** In a real storage, the positions are in the same transaction. */
    internal var onForgotten: (before: Instant, forgotten: Set<NodeNum>) -> Unit = { _, _ -> }

    internal var onTrusted: (NodeAssignment) -> Unit = {}

    override val nodes: Flow<List<Node>> = nodesByNum.map { all -> all.values.sortedBy { it.num.value } }

    override val assignments: Flow<List<NodeAssignment>> = history

    override val collars: Flow<List<OwnedCollar>> = owned.map { all -> all.values.sortedBy { it.node.value } }

    override val administrators: Flow<Map<NodeNum, Set<PublicKey>>> = obeyed

    override val bluetooth: Flow<Map<NodeNum, BluetoothState>> = access

    override suspend fun update(node: Node): AppResult<Unit> {
        node.publicKey?.let { key -> history.update { it.noting(node.num, key) } }
        return nodesByNum.put(node.num, nodesByNum.value[node.num]?.updatedWith(node) ?: node)
    }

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
        if (history.value.active(num)?.subjectId != subjectId) {
            end(at) { it.nodeNum == num || it.subjectId == subjectId }
            history.update { it + NodeAssignment(subjectId, num, at, publicKey = nodesByNum.value[num]?.publicKey) }
        }
        return DONE
    }

    override suspend fun unassign(
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit> {
        if (history.value.active(num) == null) return AppResult.Err(AppError.NotFound("assignment"))
        end(at) { it.nodeNum == num }
        return DONE
    }

    override suspend fun trustNewKey(
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit> {
        val old = history.value.active(num) ?: return AppResult.Err(AppError.NotFound("assignment"))
        if (old.isSuspect) {
            end(at) { it === old }
            history.update { it + NodeAssignment(old.subjectId, num, at, publicKey = old.newKey) }
            onTrusted(old)
        }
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
        owned.update { it - forgotten }
        obeyed.update { it - forgotten }
        access.update { it - forgotten }
        onForgotten(before, forgotten)
        return DONE
    }

    override suspend fun saveCollar(collar: OwnedCollar): AppResult<Unit> =
        when {
            collar.node !in nodesByNum.value -> AppResult.Err(AppError.NotFound("node"))
            collar.isNewerThan(owned.value[collar.node]) -> owned.put(collar.node, collar)
            else -> DONE
        }

    override suspend fun saveAdministrators(
        collar: NodeNum,
        keys: Set<PublicKey>,
    ): AppResult<Unit> =
        if (collar in nodesByNum.value) obeyed.put(collar, keys) else AppResult.Err(AppError.NotFound("node"))

    override suspend fun saveBluetooth(
        collar: NodeNum,
        state: BluetoothState,
    ): AppResult<Unit> =
        if (collar in nodesByNum.value) access.put(collar, state) else AppResult.Err(AppError.NotFound("node"))

    override suspend fun subjectOf(num: NodeNum): SubjectId? =
        history.value
            .active(num)
            ?.takeUnless {
                it.isSuspect
            }?.subjectId

    private fun end(
        at: Instant,
        which: (NodeAssignment) -> Boolean,
    ) = history.update { all -> all.map { if (it.isActive && which(it)) it.copy(unassignedAt = at) else it } }
}

private fun List<NodeAssignment>.active(num: NodeNum) = find { it.isActive && it.nodeNum == num }

private fun List<NodeAssignment>.noting(
    num: NodeNum,
    key: PublicKey,
): List<NodeAssignment> {
    val isTrusted = any { it.nodeNum == num && it.publicKey == key }
    return map {
        when {
            !it.isActive || it.nodeNum != num || isTrusted -> it
            it.publicKey == null -> it.copy(publicKey = key)
            else -> it.copy(newKey = key)
        }
    }
}
