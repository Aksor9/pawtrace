package org.pawtrace.core.database.repository

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.OutingGapEntity
import org.pawtrace.core.database.entity.OutingSubjectEntity
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.HistoryArchive
import org.pawtrace.core.domain.repository.HistoryPage
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.UserTrackPoint

internal class RoomHistoryArchive(
    private val database: PawTraceDatabase,
    private val pageSize: Int = PAGE_SIZE,
) : HistoryArchive {
    private val dao = database.archive()

    override suspend fun outings(): AppResult<List<PastOuting>> =
        guarded("read outings") {
            val gaps = dao.gaps().groupBy { it.outingId }
            val all =
                dao.outings().map { row ->
                    PastOuting(row.toModel(), gaps[row.outing.id].orEmpty().map { it.toModel() })
                }
            AppResult.Ok(all)
        }

    override suspend fun positions(after: Long?): AppResult<HistoryPage<PositionFix>> =
        guarded("read positions") {
            val rows = dao.positions(after ?: 0, pageSize)
            AppResult.Ok(HistoryPage(rows.map { it.toModel() }, rows.lastOrNull()?.id.takeIf { rows.size == pageSize }))
        }

    override suspend fun userTrack(after: Long?): AppResult<HistoryPage<UserTrackPoint>> =
        guarded("read user track") {
            val rows = database.userTracks().page(after ?: 0, pageSize)
            AppResult.Ok(HistoryPage(rows.map { it.toModel() }, rows.lastOrNull()?.id.takeIf { rows.size == pageSize }))
        }

    override suspend fun addOutings(outings: List<PastOuting>): AppResult<Unit> =
        database.write("add outings") {
            val here = dao.outingIds().toSet()
            val subjects = dao.subjectIds().toSet()
            val new = outings.filter { it.outing.id.value !in here }
            dao.addOutings(new.map { it.outing.toEntity() })
            dao.addSubjects(
                new.flatMap { past ->
                    past.outing.subjects
                        .filter { it.value in subjects }
                        .map { OutingSubjectEntity(past.outing.id.value, it.value, it in past.outing.cut.subjects) }
                },
            )
            dao.addGaps(
                new.flatMap { past ->
                    past.gaps.map { OutingGapEntity(past.outing.id.value, it.startedAt, it.endedAt) }
                },
            )
            DONE
        }

    override suspend fun addPositions(fixes: List<PositionFix>): AppResult<Unit> =
        database.write("add positions") {
            val subjects = dao.subjectIds().toSet()
            val outings = dao.outingIds().toSet()
            val known = fixes.filter { it.subjectId?.value in subjects }
            known.map { it.nodeNum }.distinct().forEach { database.nodes().insertIfNew(Node(it).toEntity()) }
            val rows = known.map { fix -> fix.copy(outingId = fix.outingId?.takeIf { it.value in outings }).toEntity() }
            dao.addPositions(rows)
            rows.mapNotNull { it.outingId }.distinct().forEach { database.activities().forget(it) }
            DONE
        }

    override suspend fun addUserTrack(points: List<UserTrackPoint>): AppResult<Unit> =
        database.write("add user track") {
            val outings = dao.outingIds().toSet()
            val rows = points.filter { it.outingId.value in outings }.map { it.toEntity() }
            database.userTracks().add(rows)
            rows.map { it.outingId }.distinct().forEach { database.activities().forget(it) }
            DONE
        }

    private companion object {
        /** Some 200 KB of text. */
        const val PAGE_SIZE = 1_000
    }
}
