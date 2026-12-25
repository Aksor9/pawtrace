package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.OutingGapEntity
import org.pawtrace.core.database.entity.OutingSubjectEntity
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.TrackingGap
import kotlin.time.Instant

internal class RoomOutingRepository(
    private val database: PawTraceDatabase,
) : OutingRepository {
    private val dao = database.outings()
    private val gaps = database.outingGaps()

    override val active: Flow<Outing?> = dao.observeActive().distinctUntilChanged().map { it?.toModel() }

    override val outings: Flow<List<Outing>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun start(outing: Outing): AppResult<Unit> =
        database.write("start outing") {
            val subjects = outing.subjects.map { it.value }
            when {
                dao.hasActive() -> {
                    AppResult.Err(AppError.OutingInProgress)
                }

                database.subjects().countSubjects(subjects) != subjects.size -> {
                    notFound("subject")
                }

                else -> {
                    dao.insert(outing.toEntity())
                    dao.insertSubjects(subjects.map { OutingSubjectEntity(outing.id.value, it) })
                    database.tracks().addToOuting(outing.id.value, subjects, outing.startedAt)
                    DONE
                }
            }
        }

    override suspend fun useGateway(
        id: OutingId,
        gateway: GatewayId,
    ): AppResult<Unit> = database.write("use gateway") { dao.useGateway(id.value, gateway.value).orNotFound("outing") }

    override suspend fun finish(
        id: OutingId,
        at: Instant,
    ): AppResult<Unit> =
        database.write("finish outing") {
            gaps.close(id.value, at)
            dao.finish(id.value, at).orNotFound("outing")
        }

    override suspend fun edit(outing: Outing): AppResult<Unit> =
        database.write("edit outing") {
            val old = dao.find(outing.id.value)
            if (old == null) {
                notFound("outing")
            } else {
                val (from, until, leftOut) = outing.cut
                dao.update(old.outing.copy(name = outing.name, notes = outing.notes, cutFrom = from, cutUntil = until))
                dao.updateSubjects(old.subjects.map { it.copy(isLeftOut = SubjectId(it.subjectId) in leftOut) })
                if (old.toModel().cut != outing.cut) database.activities().forget(outing.id.value)
                DONE
            }
        }

    override suspend fun delete(id: OutingId): AppResult<Unit> =
        database.write("delete outing") { dao.delete(id.value).orNotFound("outing") }

    override fun gaps(id: OutingId): Flow<List<TrackingGap>> =
        gaps.observeAll(id.value).distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun openGap(
        id: OutingId,
        from: Instant,
    ): AppResult<Unit> =
        database.write("open gap") {
            val outing = dao.find(id.value)?.outing
            if (outing != null && outing.endedAt == null) {
                if (!gaps.hasOpen(id.value)) gaps.insert(OutingGapEntity(id.value, from))
                DONE
            } else {
                notFound("outing")
            }
        }

    override suspend fun closeGap(
        id: OutingId,
        at: Instant,
    ): AppResult<Unit> =
        database.write("close gap") {
            gaps.close(id.value, at)
            DONE
        }
}
