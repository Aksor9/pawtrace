package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.dao.NodeDao
import org.pawtrace.core.database.entity.NodeAssignmentEntity
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

internal class RoomNodeRepository(
    private val database: PawTraceDatabase,
) : NodeRepository {
    private val dao = database.nodes()
    private val worn = database.nodeAssignments()

    override val nodes: Flow<List<Node>> =
        dao.observeNodes().distinctUntilChanged().map { all -> all.map { it.toModel() } }

    override val assignments: Flow<List<NodeAssignment>> =
        worn.observeAll().distinctUntilChanged().map { all -> all.map { it.toModel() } }

    override suspend fun update(node: Node): AppResult<Unit> =
        database.write("update node") {
            dao.merge(node)
            node.publicKey?.base64?.let { key ->
                worn.pinKey(node.num.value, key)
                worn.flagKey(node.num.value, key)
            }
            DONE
        }

    override suspend fun setHidden(
        num: NodeNum,
        hidden: Boolean,
    ): AppResult<Unit> = database.write("hide node") { dao.setHidden(num.value, hidden).orNotFound("node") }

    override suspend fun assign(
        subjectId: SubjectId,
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit> =
        database.write("assign node") {
            val node = dao.find(num.value)
            when {
                node == null -> {
                    notFound("node")
                }

                database.subjects().countSubjects(listOf(subjectId.value)) == 0 -> {
                    notFound("subject")
                }

                else -> {
                    if (worn.active(num.value)?.subjectId != subjectId.value) {
                        worn.end(num.value, subjectId.value, at)
                        start(subjectId.value, num, at, node.publicKey)
                    }
                    DONE
                }
            }
        }

    override suspend fun unassign(
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit> =
        database.write("unassign node") {
            worn.end(num.value, subjectId = null, at).orNotFound("assignment")
        }

    override suspend fun trustNewKey(
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit> =
        database.write("trust node") {
            val old = worn.active(num.value)
            when {
                old == null -> {
                    notFound("assignment")
                }

                old.newKey == null -> {
                    DONE
                }

                else -> {
                    worn.end(num.value, subjectId = null, at)
                    start(old.subjectId, num, at, old.newKey)
                    worn.attributeWaitingPosition(num.value, old.subjectId, since = old.assignedAt)
                    DONE
                }
            }
        }

    override suspend fun forgetUnassigned(
        before: Instant,
        kept: Set<NodeNum>,
    ): AppResult<Unit> =
        database.write("forget nodes") {
            dao.deletePositionsWithoutSubject(before)
            dao.deleteNeverAssigned(before, kept.map { it.value })
            DONE
        }

    override suspend fun subjectOf(num: NodeNum): SubjectId? =
        worn
            .active(num.value)
            ?.takeIf { it.newKey == null }
            ?.let { SubjectId(it.subjectId) }

    private suspend fun start(
        subjectId: String,
        num: NodeNum,
        at: Instant,
        key: String?,
    ) = worn.insert(NodeAssignmentEntity(subjectId = subjectId, nodeNum = num.value, assignedAt = at, publicKey = key))
}

/** Adds the node or completes what is known about it. Call it inside a transaction. */
internal suspend fun NodeDao.merge(news: Node) {
    val known = find(news.num.value)?.toModel()
    upsert((known?.updatedWith(news) ?: news).toEntity())
}
