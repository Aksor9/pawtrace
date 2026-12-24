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

    override val nodes: Flow<List<Node>> =
        dao.observeNodes().distinctUntilChanged().map { all -> all.map { it.toModel() } }

    override val assignments: Flow<List<NodeAssignment>> =
        dao.observeAssignments().distinctUntilChanged().map { all -> all.map { it.toModel() } }

    override suspend fun update(node: Node): AppResult<Unit> =
        database.write("update node") {
            dao.merge(node)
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
            when {
                dao.find(num.value) == null -> {
                    notFound("node")
                }

                database.subjects().countSubjects(listOf(subjectId.value)) == 0 -> {
                    notFound("subject")
                }

                else -> {
                    if (dao.subjectOf(num.value) != subjectId.value) {
                        dao.endAssignments(num.value, subjectId.value, at)
                        val assignment =
                            NodeAssignmentEntity(subjectId = subjectId.value, nodeNum = num.value, assignedAt = at)
                        dao.insert(assignment)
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
            dao.endAssignments(num.value, subjectId = null, at).orNotFound("assignment")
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

    override suspend fun subjectOf(num: NodeNum): SubjectId? = dao.subjectOf(num.value)?.let(::SubjectId)
}

/** Adds the node or completes what is known about it. Call it inside a transaction. */
internal suspend fun NodeDao.merge(news: Node) {
    val known = find(news.num.value)?.toModel()
    upsert((known?.updatedWith(news) ?: news).toEntity())
}
