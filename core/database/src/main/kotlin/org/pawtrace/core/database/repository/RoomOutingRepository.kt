package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.OutingSubjectEntity
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import kotlin.time.Instant

internal class RoomOutingRepository(
    private val database: PawTraceDatabase,
) : OutingRepository {
    private val dao = database.outings()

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
                    DONE
                }
            }
        }

    override suspend fun finish(
        id: OutingId,
        at: Instant,
    ): AppResult<Unit> = database.write("finish outing") { dao.finish(id.value, at).orNotFound("outing") }

    override suspend fun delete(id: OutingId): AppResult<Unit> =
        database.write("delete outing") { dao.delete(id.value).orNotFound("outing") }
}
