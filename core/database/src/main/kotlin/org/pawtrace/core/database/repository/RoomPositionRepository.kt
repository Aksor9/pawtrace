package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

internal class RoomPositionRepository(
    private val database: PawTraceDatabase,
) : PositionRepository {
    private val dao = database.positions()
    private val tracks = database.tracks()

    override val latest: Flow<Map<SubjectId, PositionFix>> =
        dao.observeLatest().distinctUntilChanged().map { rows ->
            rows
                .map { it.toModel() }
                .mapNotNull { fix -> fix.subjectId?.let { it to fix } }
                .toMap()
        }

    override val latestByNode: Flow<Map<NodeNum, PositionFix>> =
        dao.observeLatestByNode().distinctUntilChanged().map { rows ->
            rows.map { it.toModel() }.associateBy { it.nodeNum }
        }

    override fun track(
        subjectId: SubjectId,
        since: Instant,
    ): Flow<List<PositionFix>> =
        tracks.observeTrack(subjectId.value, since).distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override fun ofOuting(id: OutingId): Flow<List<PositionFix>> =
        tracks.observeOuting(id.value).distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override fun arrivals(id: OutingId): Flow<List<PositionFix>> =
        arrivals(tracks.observeLastOf(id.value), { tracks.ofOuting(id.value, after = it) }, { it.id })
            .map { rows -> rows.map { it.toModel() } }

    override fun latestOf(num: NodeNum): Flow<PositionFix?> =
        dao.observeLatestOf(num.value).distinctUntilChanged().map { it?.toModel() }

    override suspend fun recent(
        num: NodeNum,
        limit: Int,
    ): AppResult<List<PositionFix>> =
        guarded("read positions") { AppResult.Ok(tracks.recent(num.value, limit).map { it.toModel() }) }

    override suspend fun recentSince(
        num: NodeNum,
        since: Instant,
    ): AppResult<List<PositionFix>> =
        guarded("read positions") { AppResult.Ok(tracks.recentSince(num.value, since).map { it.toModel() }) }

    override suspend fun ingest(fix: PositionFix): AppResult<Boolean> =
        database.write("store position") {
            database.nodes().insertIfNew(fix.toNode().toEntity())
            val id = if (isUseless(fix)) ALREADY_THERE else dao.insertIfNew(fix.toEntity())
            val isNew = id != ALREADY_THERE
            if (isNew) {
                database.nodes().merge(fix.toNode())
                if (fix.subjectId == null) dao.deleteOthersWithoutSubject(fix.nodeNum.value, keptId = id)
            }
            AppResult.Ok(isNew)
        }

    private suspend fun isUseless(fix: PositionFix) =
        repeatsAnother(fix) ||
            (fix.subjectId == null && dao.hasNewerWithoutSubject(fix.nodeNum.value, fix.fixTime))

    /** The unique index can not see that a position without packet ID is the same as one that has it. */
    private suspend fun repeatsAnother(fix: PositionFix) =
        fix.packetId == null &&
            dao.exists(fix.nodeNum.value, fix.fixTime, fix.position.latE7, fix.position.lonE7)

    private companion object {
        const val ALREADY_THERE = -1L
    }
}
