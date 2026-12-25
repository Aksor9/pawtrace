package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntities
import org.pawtrace.core.database.entity.toModel
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.OutingActivity
import org.pawtrace.core.domain.repository.ActivityRepository
import org.pawtrace.core.domain.repository.PendingActivity
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId

internal class RoomActivityRepository(
    private val database: PawTraceDatabase,
) : ActivityRepository {
    private val dao = database.activities()

    override fun ofOuting(id: OutingId): Flow<OutingActivity?> =
        dao.observe(id.value).distinctUntilChanged().map { it.toModel() }

    override fun ofSubject(id: SubjectId): Flow<List<AnimalOuting>> =
        dao.observeOf(id.value).map { rows -> rows.map { it.toModel() } }

    override fun pending(version: Int): Flow<List<PendingActivity>> =
        dao.observePending(version).distinctUntilChanged().map { rows ->
            rows.map { PendingActivity(it.toModel(), it.outing.revision) }
        }

    override suspend fun save(
        pending: PendingActivity,
        activity: OutingActivity,
        version: Int,
    ): AppResult<Unit> =
        database.write("save activity") {
            val id = pending.outing.id
            if (dao.revisionOf(id.value) == pending.revision) {
                dao.delete(id.value)
                dao.insert(activity.toEntities(id, version))
                DONE
            } else {
                notFound("outing")
            }
        }
}
